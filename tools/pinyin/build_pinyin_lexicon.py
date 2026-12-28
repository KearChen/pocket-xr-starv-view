#!/usr/bin/env python3
"""Build the offline pinyin lexicon bundled in the APK (app/src/main/assets/pinyin).

Inputs (MIT licensed, downloaded separately, not kept in the repo):
  - https://github.com/mozillazg/phrase-pinyin-data/blob/master/large_pinyin.txt
  - https://github.com/mozillazg/pinyin-data/blob/master/pinyin.txt
  - https://github.com/fxsjy/jieba/blob/master/jieba/dict.txt

Usage:
  python build_pinyin_lexicon.py <data-dir> <out-dir>

Outputs:
  chars.tsv    syllable<TAB>characters in frequency order (ni<TAB>你呢泥...)
  phrases.tsv  tone-less concatenated pinyin<TAB>whole words, best first (nihao<TAB>你好,...)
"""
import os
import re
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

# words missing from phrase-pinyin-data; pinyin hand-checked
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


def norm_pinyin(s: str) -> str:
    s = s.strip().lower().translate(TONE_MAP)
    s = unicodedata.normalize("NFD", s)
    s = "".join(c for c in s if unicodedata.category(c) != "Mn")
    return re.sub(r"[^a-z]", "", s)


def main():
    if len(sys.argv) != 3:
        sys.exit("usage: build_pinyin_lexicon.py <data-dir> <out-dir>")
    data_dir, out_dir = sys.argv[1], sys.argv[2]
    os.makedirs(out_dir, exist_ok=True)

    # jieba word frequencies rank characters and whole words.
    freq = {}
    with open(os.path.join(data_dir, "jieba_dict.txt"), encoding="utf-8", errors="ignore") as f:
        for line in f:
            parts = line.split()
            if len(parts) < 2:
                continue
            try:
                f0 = int(parts[1])
            except ValueError:
                continue
            w = parts[0]
            if f0 > freq.get(w, 0):
                freq[w] = f0

    # Single characters, one line per reading.
    chars = {}
    with open(os.path.join(data_dir, "pinyin.txt"), encoding="utf-8", errors="ignore") as f:
        for line in f:
            m = re.match(r"U\+([0-9A-Fa-f]+):\s*([^#]+)", line.strip())
            if not m:
                continue
            cp = int(m.group(1), 16)
            if not 0x4E00 <= cp <= 0x9FFF:
                continue
            ch = chr(cp)
            for py in m.group(2).split(","):
                k = norm_pinyin(py)
                if k and len(k) <= 6:
                    chars.setdefault(k, set()).add(ch)
    for k in chars:
        chars[k] = sorted(chars[k], key=lambda c: (-freq.get(c, 0), c))

    # Whole words with their pinyin; keep common ones (jieba frequency >= 2) and cap 8 per key.
    buckets = {}
    with open(os.path.join(data_dir, "large_pinyin.txt"), encoding="utf-8", errors="ignore") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#") or ":" not in line:
                continue
            w, py = line.split(":", 1)
            w = w.strip()
            if not 2 <= len(w) <= 6 or any(not "\u4e00" <= ch <= "\u9fff" for ch in w):
                continue
            f0 = freq.get(w, 0)
            if f0 < 2:
                continue
            key = norm_pinyin(py)
            if 2 <= len(key) <= 24:
                buckets.setdefault(key, []).append((f0, w))

    def add_word(word, pinyin, rank_score):
        key = norm_pinyin(pinyin)
        if key and word:
            buckets.setdefault(key, []).append((rank_score, word))

    seen_curated = set()
    for word in CURATED.split():
        if word in seen_curated:
            continue
        seen_curated.add(word)
        # Find its pinyin from phrase data or the manual table.
        py = MANUAL_PINYIN.get(word)
        if not py:
            # lazy lookup in large_pinyin
            if not hasattr(main, "_pinyin_by_word"):
                table = {}
                with open(os.path.join(data_dir, "large_pinyin.txt"), encoding="utf-8", errors="ignore") as f:
                    for line in f:
                        line = line.strip()
                        if ":" in line and not line.startswith("#"):
                            w0, p0 = line.split(":", 1)
                            table.setdefault(w0.strip(), p0.strip())
                main._pinyin_by_word = table
            py = main._pinyin_by_word.get(word)
        if py:
            add_word(word, py, 2_000_000)
        else:
            sys.stderr.write("warning: no pinyin for curated word %s\n" % word)

    out_phrases = []
    total = 0
    for key, items in buckets.items():
        items.sort(key=lambda x: (-x[0], len(x[1]), x[1]))
        seen = []
        for _, w in items:
            if w not in seen:
                seen.append(w)
            if len(seen) >= 8:
                break
        if items[0][0] < 10 and seen[0] not in seen_curated:
            continue
        out_phrases.append((key, seen))
        total += len(seen)
    out_phrases.sort(key=lambda x: x[0])

    with open(os.path.join(out_dir, "phrases.tsv"), "w", encoding="utf-8", newline="\n") as f:
        for k, ws in out_phrases:
            f.write(k + "\t" + ",".join(ws) + "\n")
    with open(os.path.join(out_dir, "chars.tsv"), "w", encoding="utf-8", newline="\n") as f:
        for k in sorted(chars):
            f.write(k + "\t" + "".join(chars[k][:64]) + "\n")

    print("phrases: %d keys, %d candidates; chars: %d syllables" % (len(out_phrases), total, len(chars)))
    for path in ("phrases.tsv", "chars.tsv"):
        print(path, os.path.getsize(os.path.join(out_dir, path)), "bytes")


if __name__ == "__main__":
    main()