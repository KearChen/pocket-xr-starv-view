#!/usr/bin/env python3
"""Build the offline pinyin lexicon bundled in the APK (app/src/main/assets/pinyin).

The phrase data comes from rime-ice (GPL-3.0), specifically:
  - cn_dicts/8105.dict.yaml   single characters with weights
  - cn_dicts/base.dict.yaml   words with pinyin and weights
  - cn_dicts/ext.dict.yaml    extended words with pinyin and weights
  - cn_dicts/others.dict.yaml extra / dialect pronunciations
  - https://github.com/iDvel/rime-ice

The raw rime-ice files are downloaded separately and are not kept in the repo. A
downloaded copy usually has names such as ``cn_dicts_base.dict.yaml`` or lives under
``cn_dicts/base.dict.yaml``; both layouts are accepted.

Usage:
  python build_pinyin_lexicon.py <rime-data-dir> <out-dir>

Outputs:
  chars.tsv    syllable<TAB>characters in frequency order (ni<TAB>你呢泥...)
  phrases.bin  compact, sorted phrase index (see the format notes below)
  prefix.bin   top completions for every 1-4 letter pinyin prefix

phrases.bin format (all integers little-endian):
  header:  magic "PXPH" (4 bytes), version (uint32 = 1), block_size (uint32 = 32),
           block_count (uint32), key_count (uint32)
  offsets: block_count + 1 uint32 absolute file offsets into `data`
  blocks:  up to block_size entries, keys sorted lexicographically
  entry:   key_len (uint8), key (ASCII lower-case a-z), score (uint8, log2 weight * 8),
           cand_count (uint8), repeated cand_count times: word_len (uint8), word (UTF-8)
Candidates within an entry are already ordered best first, so no weights are stored.

prefix.bin format (all integers little-endian):
  header:  magic "PXPF" (4 bytes), version (uint32 = 1), count (uint32)
  offsets: count + 1 uint32 absolute file offsets into `data`
  entry:   prefix_len (uint8), prefix (ASCII lower-case a-z), cand_count (uint8),
           repeated cand_count times: word_len (uint8), word (UTF-8)
Short prefixes are pre-ranked by weight because with 770k+ keys the lexicographically
first keys under ``shi``/``zhong`` are mostly rare long-tail words, not the common ones.
"""
import math
import os
import re
import struct
import sys
import unicodedata

# Everyday words and app names used in the glasses; placed first within their pinyin key.
CURATED = """
微信 抖音 淘宝 京东 支付宝 高德 美团 拼多多 小红书 哔哩哔哩 滴滴 饿了么 快手 微博 知乎 百度
华为 小米 红米 魅族 星纪魅族 小程序 扫一扫 二维码 视频通话 手机号 验证码 充电器 充电宝
蓝牙耳机 空间键盘 空间通知 控制中心 输入法 通知 设置 截图 录音 相册 日历 天气 地图 导航
外卖 快递 打车 付款 收款 转账 红包 钱包 密码 账号 登录 注册 退出 发送 接收 撤回 语音 视频
电话 联系人 朋友圈 公众号 收藏 点赞 评论 分享 复制 粘贴 搜索 打开 关闭 确定 取消 确认 删除
编辑 保存 下载 上传 安装 更新 卸载 系统 版本 功能 权限 网络 蓝牙 无线 流量 电量 充电 电池
亮度 音量 静音 震动 来电 闹钟 提醒 待办 备忘录 笔记 文件 文件夹 图片 照片 音乐 电影 游戏 直播
购物 订单 物流 公交 地铁 驾车 步行 骑行 酒店 机票 火车票 景点 门票 医院 药店 挂号 社保 公积金
银行 信用卡 还款 理财 基金 股票 汇率 日程 会议 邮件 群聊 私聊 消息 未读 置顶 免打扰 好友 群主
管理员 条形码 付款码 乘车码 健康码 身份证 驾驶证 行驶证 护照 预订 点餐 排队 取号 评价 投诉 客服
售后 退款 退货 换货 发票 保修 维修 上门 预约 体检 报告 处方 用药 医保 报销 缴费 充值 提现 绑定
解绑 实名 认证 授权 隐私 安全 指纹 人脸 锁屏 壁纸 主题 字体 字号 深色 浅色 护眼 夜间 模式 旋转
投屏 截屏 录屏 镜像 扩展 桌面 电脑 手机 平板 手表 眼镜 耳机 音箱 键盘 鼠标 手柄 数据线 转换器
扩展坞 会员 优惠券 满减 秒杀 拼团 预售 尾款 定金 运费 包邮 发货 签收 晒单 返现 积分 签到 任务
抽奖 活动 福利 新人 邀请 推荐 发现 附近 同城 关注 粉丝 动态 作品 直播间 弹幕 礼物 打赏 收益
账单 明细 统计 报表 数据 分析 图表 表格 文档 演示 幻灯片 思维导图 流程图 代码 编程 开发 测试
部署 服务器 数据库 接口 需求 设计 产品 运营 市场 销售 客户 合同 报价 方案 项目 进度 周报 日报
月报 总结 计划 目标 复盘 会议纪要 好的 收到 可以 没问题 谢谢 不客气 辛苦了 晚安 早安 在吗
怎么了 为啥 好的吧 马上 等我 知道了 明白了 待会 一会儿 拜拜 哈哈哈 笑死 离谱 确实 真的假的
发一下 看一下 说一下 听一下 吃了吗 干嘛呢 到家了 出发了 路上 堵车 开会 加班 下班 周末 放假
旅游 火锅 奶茶 咖啡
"""

# Words missing from rime-ice (or preferred with a particular reading); pinyin hand-checked.
MANUAL_PINYIN = {
    "美团": "mei tuan",
    "饿了么": "e le me",
    "魅族": "mei zu",
    "星纪魅族": "xing ji mei zu",
    "小程序": "xiao cheng xu",
    "扫一扫": "sao yi sao",
    "视频通话": "shi pin tong hua",
    "手机号": "shou ji hao",
    "蓝牙耳机": "lan ya er ji",
    "空间键盘": "kong jian jian pan",
    "空间通知": "kong jian tong zhi",
    "控制中心": "kong zhi zhong xin",
    "未读": "wei du",
    "免打扰": "mian da rao",
    "付款码": "fu kuan ma",
    "乘车码": "cheng che ma",
    "健康码": "jian kang ma",
    "取号": "qu hao",
    "人脸": "ren lian",
    "护眼": "hu yan",
    "拼团": "pin tuan",
    "晒单": "shai dan",
    "同城": "tong cheng",
    "会议纪要": "hui yi ji yao",
    "好的": "hao de",
    "辛苦了": "xin ku le",
    "在吗": "zai ma",
    "好的吧": "hao de ba",
    "等我": "deng wo",
    "明白了": "ming bai le",
    "哈哈哈": "ha ha ha",
    "笑死": "xiao si",
    "真的假的": "zhen de jia de",
    "发一下": "fa yi xia",
    "看一下": "kan yi xia",
    "说一下": "shuo yi xia",
    "听一下": "ting yi xia",
    "吃了吗": "chi le ma",
    "干嘛呢": "gan ma ne",
    "到家了": "dao jia le",
    "出发了": "chu fa le",
}

TONE_MAP = str.maketrans({"ü": "v", "ǖ": "v", "ǘ": "v", "ǚ": "v", "ǜ": "v", "Ü": "v"})
CURATED_WEIGHT = 50_000_000
MAX_KEY_LETTERS = 24
MAX_CANDIDATES_PER_KEY = 16
MAX_ABBRS_PER_KEY = 8
MAX_ABBR_LETTERS = 12
BLOCK_SIZE = 32
MAGIC = b"PXPH"
FORMAT_VERSION = 1


def norm_pinyin(s: str) -> str:
    s = s.strip().lower().translate(TONE_MAP)
    s = unicodedata.normalize("NFD", s)
    s = "".join(c for c in s if unicodedata.category(c) != "Mn")
    return re.sub(r"[^a-z]", "", s)


def pinyin_key(text: str):
    """Turn a rime pinyin field (``ni hao`` / ``lü xing``) into a compact key, or None."""
    syllables = []
    for raw in text.strip().lower().replace("'", " ").split():
        s = norm_pinyin(raw)
        if not s or len(s) > 6:
            return None
        syllables.append(s)
    if not syllables:
        return None
    key = "".join(syllables)
    if not 2 <= len(key) <= MAX_KEY_LETTERS:
        return None
    return key


def find_dict(data_dir: str, name: str):
    candidates = [
        os.path.join(data_dir, "cn_dicts_%s.dict.yaml" % name),
        os.path.join(data_dir, "cn_dicts", "%s.dict.yaml" % name),
        os.path.join(data_dir, "%s.dict.yaml" % name),
    ]
    for path in candidates:
        if os.path.isfile(path):
            return path
    sys.exit("missing rime-ice dictionary %s (looked in %s)" % (name, data_dir))


def dict_lines(path: str):
    """Yield tab-separated body lines after the YAML ``...`` separator."""
    in_body = False
    with open(path, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\r\n")
            if not in_body:
                if line.strip() == "...":
                    in_body = True
                continue
            if not line or line.lstrip().startswith("#"):
                continue
            yield line


def load_chars(path: str):
    """syllable -> {char: weight} from the 8105 character table."""
    table = {}
    for line in dict_lines(path):
        parts = line.split("\t")
        if len(parts) < 2:
            continue
        ch = parts[0].strip()
        syllable = norm_pinyin(parts[1])
        if len(ch) != 1 or not syllable or len(syllable) > 6:
            continue
        try:
            weight = int(parts[2]) if len(parts) > 2 and parts[2].strip() else 1
        except ValueError:
            weight = 1
        bucket = table.setdefault(syllable, {})
        if weight > bucket.get(ch, -1):
            bucket[ch] = weight
    return table


def add_entries(path: str, default_weight: int, buckets: dict, word_keys: dict, stats: dict,
                abbr_buckets: dict = None, word_abbr: dict = None):
    """Add word entries that carry an explicit pinyin column (word<TAB>pinyin[<TAB>weight])."""
    for line in dict_lines(path):
        parts = line.split("\t")
        if len(parts) < 2:
            stats["skipped"] += 1
            continue
        word = parts[0].strip()
        if not word:
            stats["skipped"] += 1
            continue
        key = pinyin_key(parts[1])
        if key is None:
            stats["skipped"] += 1
            continue
        try:
            weight = int(parts[2]) if len(parts) > 2 and parts[2].strip() else default_weight
        except ValueError:
            weight = default_weight
        buckets.setdefault(key, []).append((word, weight))
        # Remember the highest-weighted reading for curated-word pinyin lookup.
        prev = word_keys.get(word)
        if prev is None or weight > prev[0]:
            word_keys[word] = (weight, key)
        if abbr_buckets is not None:
            tokens = [norm_pinyin(raw) for raw in parts[1].strip().lower().replace("'", " ").split()]
            # The pinyin column normally has one syllable per Chinese character; only build reliable
            # initials for those entries (e.g. 微信 -> wx, 中国 -> zg).
            if (len(tokens) >= 2 and len(tokens) == len(word)
                    and all(t and len(t) <= 6 for t in tokens)):
                abbr = "".join(t[0] for t in tokens)
                if 2 <= len(abbr) <= MAX_ABBR_LETTERS:
                    abbr_buckets.setdefault(abbr, []).append((word, weight))
                    if word_abbr is not None:
                        old = word_abbr.get(word)
                        if old is None or weight > old[0]:
                            word_abbr[word] = (weight, abbr)
        stats["entries"] += 1


def score_byte(weight: int) -> int:
    if weight <= 1:
        return 0
    return min(255, max(0, int(round(math.log2(weight) * 8))))


def merge_buckets(buckets: dict, cap: int = MAX_CANDIDATES_PER_KEY):
    """Deduplicate candidates per key, sort by weight desc, and cap each key."""
    merged = {}
    total = 0
    for key in sorted(buckets):
        best = {}
        for word, weight in buckets[key]:
            if word not in best or weight > best[word]:
                best[word] = weight
        if not best:
            continue
        ordered = sorted(best.items(), key=lambda item: (-item[1], len(item[0]), item[0]))
        words = ordered[:cap]
        merged[key] = words
        total += len(words)
    return merged, total


def encode_entry(key: str, words, score: int = 0, with_score: bool = False):
    entry = bytearray()
    kb = key.encode("ascii")
    if not 1 <= len(kb) <= 255:
        raise ValueError("bad key length: %r" % key)
    if not 1 <= len(words) <= 255:
        raise ValueError("bad candidate count for %r" % key)
    entry.append(len(kb))
    entry.extend(kb)
    if with_score:
        entry.append(score)
    entry.append(len(words))
    for word in words:
        wb = word.encode("utf-8")
        if not 1 <= len(wb) <= 255:
            raise ValueError("word too long (%d bytes): %r" % (len(wb), word))
        entry.append(len(wb))
        entry.extend(wb)
    return entry


def build_phrases_binary(merged: dict) -> bytes:
    keys = sorted(merged)
    block_count = (len(keys) + BLOCK_SIZE - 1) // BLOCK_SIZE
    header_size = 20 + (block_count + 1) * 4
    data = bytearray()
    offsets = [header_size]
    pos = header_size

    for block_start in range(0, len(keys), BLOCK_SIZE):
        for key in keys[block_start:block_start + BLOCK_SIZE]:
            ordered = merged[key]
            entry = encode_entry(key, [w for w, _ in ordered], score_byte(ordered[0][1]), with_score=True)
            data.extend(entry)
            pos += len(entry)
        offsets.append(pos)

    if len(offsets) != block_count + 1:
        raise AssertionError("offset table mismatch")
    if block_count == 0:
        offsets = [header_size]
    blob = bytearray()
    blob.extend(struct.pack("<4sIIII", MAGIC, FORMAT_VERSION, BLOCK_SIZE, block_count, len(keys)))
    for off in offsets:
        blob.extend(struct.pack("<I", off))
    blob.extend(data)
    return bytes(blob)


def build_prefix_index(merged: dict, max_prefix: int = 4, top_k: int = 8) -> dict:
    """For each short prefix, the best few completions by weight (then shorter key)."""
    keys = sorted(merged)
    result = {}
    for plen in range(1, max_prefix + 1):
        cur_pref = None
        best = {}

        def flush():
            if cur_pref is None or not best:
                return
            ordered = sorted(best.items(), key=lambda item: item[1])[:top_k]
            result[cur_pref] = [word for word, _ in ordered]

        for key in keys:
            if len(key) <= plen:
                continue
            pref = key[:plen]
            if pref != cur_pref:
                flush()
                cur_pref = pref
                best = {}
            for rank, (word, weight) in enumerate(merged[key][:4]):
                priority = (-weight, rank, len(key), key)
                old = best.get(word)
                if old is None or priority < old:
                    best[word] = priority
        flush()
    return result


def build_prefix_binary(prefix_map: dict) -> bytes:
    prefixes = sorted(prefix_map)
    count = len(prefixes)
    header_size = 12 + (count + 1) * 4
    data = bytearray()
    offsets = [header_size]
    pos = header_size
    for pref in prefixes:
        entry = encode_entry(pref, prefix_map[pref])
        data.extend(entry)
        pos += len(entry)
        offsets.append(pos)
    blob = bytearray(struct.pack("<4sII", b"PXPF", FORMAT_VERSION, count))
    for off in offsets:
        blob.extend(struct.pack("<I", off))
    blob.extend(data)
    return bytes(blob)


def main():
    if len(sys.argv) != 3:
        sys.exit("usage: build_pinyin_lexicon.py <rime-data-dir> <out-dir>")
    data_dir, out_dir = sys.argv[1], sys.argv[2]
    os.makedirs(out_dir, exist_ok=True)

    chars_table = load_chars(find_dict(data_dir, "8105"))
    buckets = {}
    word_keys = {}
    abbr_buckets = {}
    word_abbr = {}
    stats = {"entries": 0, "skipped": 0}
    add_entries(find_dict(data_dir, "base"), 100, buckets, word_keys, stats, abbr_buckets, word_abbr)
    add_entries(find_dict(data_dir, "ext"), 100, buckets, word_keys, stats, abbr_buckets, word_abbr)
    add_entries(find_dict(data_dir, "others"), 50, buckets, word_keys, stats, abbr_buckets, word_abbr)

    # Curated everyday words: give them a strong boost so they stay first in their key.
    seen_curated = set()
    curated_added = 0
    for word in CURATED.split():
        if word in seen_curated:
            continue
        seen_curated.add(word)
        py = MANUAL_PINYIN.get(word)
        if py is not None:
            key = pinyin_key(py)
            tokens = [norm_pinyin(raw) for raw in py.strip().lower().replace("'", " ").split()]
            abbr = "".join(t[0] for t in tokens) if tokens and all(t and len(t) <= 6 for t in tokens) else None
        else:
            entry = word_keys.get(word)
            key = entry[1] if entry else None
            entry_abbr = word_abbr.get(word)
            abbr = entry_abbr[1] if entry_abbr else None
        if key is None:
            sys.stderr.write("warning: no pinyin for curated word %s\n" % word)
            continue
        buckets.setdefault(key, []).append((word, CURATED_WEIGHT))
        if abbr and 2 <= len(abbr) <= MAX_ABBR_LETTERS:
            abbr_buckets.setdefault(abbr, []).append((word, CURATED_WEIGHT))
        curated_added += 1

    merged, total_candidates = merge_buckets(buckets)
    blob = build_phrases_binary(merged)
    with open(os.path.join(out_dir, "phrases.bin"), "wb") as f:
        f.write(blob)
    prefix_map = build_prefix_index(merged)
    prefix_blob = build_prefix_binary(prefix_map)
    with open(os.path.join(out_dir, "prefix.bin"), "wb") as f:
        f.write(prefix_blob)
    abbr_merged, total_abbr = merge_buckets(abbr_buckets, cap=MAX_ABBRS_PER_KEY)
    abbr_map = {key: [word for word, _ in words] for key, words in abbr_merged.items()}
    abbr_blob = build_prefix_binary(abbr_map)
    with open(os.path.join(out_dir, "abbr.bin"), "wb") as f:
        f.write(abbr_blob)

    with open(os.path.join(out_dir, "chars.tsv"), "w", encoding="utf-8", newline="\n") as f:
        for syllable in sorted(chars_table):
            items = sorted(chars_table[syllable].items(), key=lambda item: (-item[1], item[0]))
            f.write(syllable + "\t" + "".join(ch for ch, _ in items[:64]) + "\n")

    print("rime entries: %d (skipped %d)" % (stats["entries"], stats["skipped"]))
    print("curated words: %d" % curated_added)
    print("phrases: %d keys, %d candidates" % (len(merged), total_candidates))
    print("prefix table: %d prefixes" % len(prefix_map))
    print("abbr table: %d initials, %d candidates" % (len(abbr_map), total_abbr))
    print("chars: %d syllables" % len(chars_table))
    for name in ("phrases.bin", "prefix.bin", "abbr.bin", "chars.tsv"):
        print(name, os.path.getsize(os.path.join(out_dir, name)), "bytes")


if __name__ == "__main__":
    main()