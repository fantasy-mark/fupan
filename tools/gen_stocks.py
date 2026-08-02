#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
生成预置的 A 股代码表 app/src/main/assets/stocks.db。

这是一个**构建期**脚本 —— APP 本身不联网、不声明 INTERNET 权限（design D6）。
本脚本联网只是为了产出一份静态数据文件打进 APK。

用法：
    python tools/gen_stocks.py                # 全量拉取并生成
    python tools/gen_stocks.py --pages 3      # 只拉 3 页，用于快速验证链路
    python tools/gen_stocks.py --from-cache   # 复用 tools/_cache 下已拉取的分页

设计要点
--------
1. 建表语句与 identity hash 不是手写的，而是从 Room 自己导出的 schema JSON
   （app/schemas/com.example.fupan.data.stock.StockDatabase/1.json）里读出来的。
   这样只要改了 StockInfo 实体，重跑本脚本即可，预置库的 schema 校验不可能对不上。
   手写建表语句是这类预置库最常见的翻车点。

2. 走 curl 子进程而不是 requests/urllib —— 本机 Python 的 TLS 握手对该站点
   频繁超时，而 curl 稳定。这不是洁癖问题，是实测结果。

3. 数据源为新浪的批量行情接口（非公开接口）。若它改版，受影响的只有本脚本，
   已发布 APK 里的 stocks.db 不受影响 —— 这正是把它放在构建期的原因。

更新流程
--------
    1) pip install pypinyin
    2) python tools/gen_stocks.py
    3) 确认输出的条数与抽样结果合理
    4) 重新构建 APK；用户升级后自动获得新代码表，用户数据不受影响（design D4）
"""

import argparse
import json
import os
import sqlite3
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
SCHEMA_JSON = os.path.join(
    ROOT, "app", "schemas", "com.example.fupan.data.stock.StockDatabase", "1.json"
)
OUT_DB = os.path.join(ROOT, "app", "src", "main", "assets", "stocks.db")
CACHE_DIR = os.path.join(HERE, "_cache")

SINA_URL = (
    "https://vip.stock.finance.sina.com.cn/quotes_service/api/json_v2.php/"
    "Market_Center.getHQNodeData?page={page}&num={num}&sort=symbol&asc=1&node=hs_a"
)
PAGE_SIZE = 100
MAX_PAGES = 200          # 安全上限，正常约 55 页
RETRIES = 3


# ---------------------------------------------------------------- 抓取

def fetch_page(page, num=PAGE_SIZE, use_cache=False):
    """拉一页，返回 list[dict]。失败重试 RETRIES 次，仍失败则抛异常。"""
    os.makedirs(CACHE_DIR, exist_ok=True)
    cache_file = os.path.join(CACHE_DIR, "p%d.json" % page)

    if use_cache and os.path.exists(cache_file):
        with open(cache_file, encoding="utf-8") as f:
            return json.load(f)

    url = SINA_URL.format(page=page, num=num)
    last_err = None
    for attempt in range(RETRIES):
        try:
            subprocess.run(
                [
                    "curl", "-sS", "-m", "30", "--fail",
                    "-H", "Referer: https://finance.sina.com.cn",
                    "-H", "User-Agent: Mozilla/5.0",
                    url, "-o", cache_file,
                ],
                check=True,
                capture_output=True,
            )
            with open(cache_file, encoding="utf-8") as f:
                return json.load(f)
        except Exception as e:                      # noqa: BLE001
            last_err = e
            time.sleep(1.5 * (attempt + 1))
    raise RuntimeError("page %d 拉取失败: %s" % (page, last_err))


def fetch_all(max_pages, use_cache=False):
    """翻页直到返回空，返回 {code: (name, market)}。"""
    from_pinyin = {}
    rows = {}
    for page in range(1, max_pages + 1):
        items = fetch_page(page, use_cache=use_cache)
        if not items:
            break
        for it in items:
            symbol = (it.get("symbol") or "").strip()
            code = (it.get("code") or "").strip()
            name = normalize_name(it.get("name") or "")
            if not code or not name or len(symbol) < 2:
                continue
            market = symbol[:2].upper()             # sh/sz/bj -> SH/SZ/BJ
            if market not in ("SH", "SZ", "BJ"):
                continue
            rows[code] = (name, market)
        print("  page %-3d 累计 %d 只" % (page, len(rows)))
        if len(items) < PAGE_SIZE:
            break
    del from_pinyin
    return rows


# ---------------------------------------------------------------- 拼音

def normalize_name(raw):
    """
    规范化股票名称。

    新浪返回的名称里有两个坑，都会直接伤到检索：
      · 全角字母 —— 「万 科Ａ」里的 Ａ 是 U+FF21 而非 ASCII 'A'，
        不转换的话用户敲 wka 永远匹配不到万科（isalnum() 对全角字符返回 True，
        所以它能一路混过拼音过滤）。NFKC 归一化即可解决。
      · 名称内的空白 —— 「万 科Ａ」中间那个空格是源数据的排版填充，去掉。
    """
    import unicodedata

    name = unicodedata.normalize("NFKC", raw)
    return "".join(name.split())


def build_pinyin(name):
    """
    返回 (首字母, 全拼)。

    名称里混有英文/数字/符号是常态（TCL科技、*ST 系列、N 开头的新股），
    因此非汉字部分按字符逐个降级为小写字母，符号直接丢弃。
    传入的 name 应当已经过 [normalize_name] 处理。
    """
    from pypinyin import lazy_pinyin

    parts = lazy_pinyin(name, errors=lambda chars: [c.lower() for c in chars])
    parts = ["".join(ch for ch in p if ch.isalnum()) for p in parts]
    parts = [p for p in parts if p]
    abbr = "".join(p[0] for p in parts)
    full = "".join(parts)
    return abbr, full


# ---------------------------------------------------------------- 生成 DB

def load_room_schema():
    """从 Room 导出的 schema JSON 里取建表语句、索引与 identity hash。"""
    if not os.path.exists(SCHEMA_JSON):
        sys.exit(
            "找不到 Room schema: %s\n"
            "请先跑一次 gradle :app:kspDebugKotlin 让 Room 导出 schema。" % SCHEMA_JSON
        )
    with open(SCHEMA_JSON, encoding="utf-8") as f:
        db = json.load(f)["database"]

    entity = db["entities"][0]
    table = entity["tableName"]
    create_sql = entity["createSql"].replace("${TABLE_NAME}", table)
    index_sql = [
        i["createSql"].replace("${TABLE_NAME}", table) for i in entity.get("indices", [])
    ]
    return table, create_sql, index_sql, db["setupQueries"]


def write_db(rows):
    table, create_sql, index_sql, setup_queries = load_room_schema()

    os.makedirs(os.path.dirname(OUT_DB), exist_ok=True)
    if os.path.exists(OUT_DB):
        os.remove(OUT_DB)

    conn = sqlite3.connect(OUT_DB)
    cur = conn.cursor()

    # room_master_table + identity hash，缺了 Room 会在运行时报
    # "Pre-packaged database has an invalid schema"
    for q in setup_queries:
        cur.execute(q)

    cur.execute(create_sql)
    for q in index_sql:
        cur.execute(q)

    records = []
    for code, (name, market) in sorted(rows.items()):
        abbr, full = build_pinyin(name)
        records.append((code, name, market, abbr, full))

    cur.executemany(
        "INSERT INTO %s (code, name, market, pinyin_abbr, pinyin_full) "
        "VALUES (?, ?, ?, ?, ?)" % table,
        records,
    )
    conn.commit()

    # 预置库体积直接进 APK，VACUUM 一下
    cur.execute("VACUUM")
    conn.commit()
    conn.close()
    return records


# ---------------------------------------------------------------- main

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--pages", type=int, default=MAX_PAGES, help="最多拉多少页")
    ap.add_argument("--from-cache", action="store_true", help="复用已缓存的分页")
    args = ap.parse_args()

    try:
        import pypinyin  # noqa: F401
    except ImportError:
        sys.exit("缺少依赖：pip install pypinyin")

    print("拉取新浪 A 股列表...")
    rows = fetch_all(args.pages, use_cache=args.from_cache)
    if not rows:
        sys.exit("一条也没拉到，检查网络或接口是否改版")

    print("生成 %s ..." % OUT_DB)
    records = write_db(rows)

    size_kb = os.path.getsize(OUT_DB) / 1024
    by_market = {}
    for r in records:
        by_market[r[2]] = by_market.get(r[2], 0) + 1

    print()
    print("完成：%d 只，%.0f KB" % (len(records), size_kb))
    print("市场分布：%s" % ", ".join("%s=%d" % kv for kv in sorted(by_market.items())))
    print("抽样：")
    for r in records[:3] + records[len(records) // 2: len(records) // 2 + 2]:
        print("   %s %-8s %s  abbr=%s full=%s" % (r[0], r[2], r[1], r[3], r[4]))


if __name__ == "__main__":
    main()
