# 多窗口冻结（其它窗口不刷新）根因与修复

测试机：小米 25098PN5AC（pandora），Android 17 / HyperOS 4（`OS4.0.10.0.XBLCNXM`，fingerprint `Xiaomi/pandora/pandora:17/CP2A.260605.016/OS4.0.10.0.XBLCNXM:user/release-keys`），KernelSU Next 3.4.2。
场景：Pocket XR 1.9.3 + StarV View（XGG010C），开启 120 Hz 后同时开 ≥2 个虚拟屏窗口。

## 结论（一句话）

**是系统（HyperOS 4）的问题**：小米改写的 `libsurfaceflinger.so` 在 `SurfaceFlinger::addOutputsToRefreshArgs()` 里用**一个全 SF 共享的计数器**对虚拟屏做 120 Hz 下的跳帧门控；同时存在 2 个 60 Hz 虚拟屏时，计数器每帧按 `0→1→0→1` 交替，导致遍历顺序里**第一个虚拟屏永远被跳过**（画面冻结，声音 / 触控照常），第二个每个 vsync 都合成。AOSP 17 源码没有这段逻辑，Pocket XR 侧也没有问题。

## 证据链

1. **atrace（gfx）**
   - 60 Hz 基线（2 s）：`present for Pocket XR: Edge` 121 次、`present for Pocket XR: 36氪` 121 次（各约 60/s），物理屏 / 眼镜正常。
   - 120 Hz 冻结期（3 s，触摸注入保持 boost）：`36氪` 361 次（约 120/s，主线程 / offload 线程交替），**`Edge` 0 次**；整份 trace 里没有出现过 `Edge` 字样。物理屏、眼镜 `XGG010C` 照常每帧合成。
2. **dumpsys SurfaceFlinger / dumpsys display**
   - 两块虚拟屏在 SF 里状态完全正常：`isEnabled=true isSecure=false usesDeviceComposition=false usesClientComposition=true isVirtualDisplay=true`，layerStack 分别为 165（Edge）/ 167（36氪），layer 列表正常。
   - 两者 `mRequestedRefreshRate=60.0`、`supportedModes` 只有 60 Hz；`mAdjustedRefreshRate`（DisplayDevice+0x150）在创建时由 `DisplayDevice::adjustRefreshRate(创建时的 pacesetter 刷新率)` 定死为 60 Hz。
3. **AOSP `android17-release` 源码**
   - `frameworks/native/services/surfaceflinger/SurfaceFlinger.cpp` 的 `addOutputsToRefreshArgs()` 对虚拟屏只有两道过滤：`isVsyncInPhase(pacesetter.expectedPresentTime(), display->getAdjustedRefreshRate())`（`Scheduler.cpp:505` → `VSyncPredictor.cpp:423`，除不尽 divisor 就返回 true）和 `isUniqueOutputLayerStack()`（重复时会打 `DD` 日志 `Existing layer stack ID ... dropping display`）。
   - AOSP 的 `VsyncTimeline::isVSyncInPhase()` 在 `divisor > 1` 时会打一条 trace instant `vsync in: %.2f sequence: %ld divisor: %zu`（`VSyncPredictor.cpp:951`）。但 120 Hz 冻结期的 trace 里 `vsync in %.2fms`、`mLastCommittedVsync in` 这类 instant 事件都有，**`divisor` 事件一条都没有** → 设备上的 SF 根本没走这段 AOSP 逻辑。
4. **反汇编设备 `/system_ext/lib64/libsurfaceflinger.so`**（llvm-objdump，版本 sha256 `14dfd52d...0f4ea6`，14.4 MB）
   - `SurfaceFlinger::addOutputsToRefreshArgs`（0x511660–0x512670）里**没有** `bl Scheduler::isVsyncInPhase`；虚拟屏循环（0x511c78 起）被小米换成了自己的 `refresh-rate gate`：

     ```c
     // 从 0x511c78 - 0x511d48 反推（this = x28 = SurfaceFlinger*）
     for (auto& [_, display] : mDisplays) {
         if (!display->isVirtual()) continue;                       // vtable isVirtual()
         Fps refreshRate = display->getAdjustedRefreshRate();       // ldr s8, [displayDevice+0x150]
         if ((int)refreshRate > 0) {
             int divisor = (int)getPacesetterRefreshRate() / (int)refreshRate;   // bl 0x4c4544
             if (divisor != 0) {
                 uint32_t c = *(uint32_t*)(this + 0x78);            // 全 SF 共享计数器
                 c = (c + 1) % divisor;
                 *(uint32_t*)(this + 0x78) = c;
             } else {
                 c = *(uint32_t*)(this + 0x78);
             }
             if (c != 0) {
                 if (*(uint8_t*)(this + 0xc20) == 1)
                     ALOGD("Virtual display %s skipped geometry change by refresh-rate gate, pending rebuild for next composition", name);
                 continue;                                          // 跳过本帧，不进 refreshArgs.outputs
             }
         }
         // 正常走 isUniqueOutputLayerStack + offload/mainThread 分支，加入 outputs
     }
     ```
   - 那句 `Virtual display %s skipped geometry change by refresh-rate gate, ...` 确实存在于 .so 的 .rodata（0x19e472），分支在 0x511ce8–0x512114。
   - 0x511cd8 是 `ldrb/cmp/b.ne` 之后的判定：`fcmp s8,#0` / `b.le include`（0x511cd4，refreshRate<=0 直接纳入）/ `cbz w8, include`（0x511cd8，计数器为 0 才纳入），否则 `b.ne 0x511c6c` 跳过。
5. **代入数值**：pacesetter 内屏 = 120 Hz，虚拟屏 adjustedRefreshRate = 60 Hz → `divisor = 120/60 = 2`。`mDisplays` 遍历顺序固定（Edge 在前、36氪 在后）：
   - 每帧开始时计数器都是 0（上一帧末尾 36氪 把它又置回了 0），所以每帧序列完全相同：
     - Edge：`c = (0+1)%2 = 1` → **跳过**
     - 36氪：`c = (1+1)%2 = 0` → **合成**
   - 结果：Edge 永远被跳过，36氪 每帧都合成（约 120/s）。
   - 60 Hz 时 `divisor = 60/60 = 1` → `c = (c+1)%1 = 0` 恒成立 → 两块屏都正常合成。这就是「只有触摸 boost 到 120 Hz 期间才冻、回 60 立刻恢复」「两块屏里偏偏 Edge 冻、36氪 正常（甚至跑到 120/s）」的原因；也解释了为什么 ≥2 个虚拟屏才触发（只有 1 个时会正确地每 2 帧合成 1 帧）。

## 修复（KernelSU 模块 `starv_vds_gate_fix`）

对设备自己的 `libsurfaceflinger.so` 打 1 条指令补丁，让门控永远走「纳入本帧合成」：

| 地址 | 原指令 | 补丁后 |
| --- | --- | --- |
| `0x511cd8`（文件偏移同值） | `cbz w8, 0x511d4c` = `a8 03 00 34` | `b 0x511d4c` = `1d 00 00 14` |

- 只改 4 字节，其余逻辑不动；补丁后 sha256 `81cee71456577ab315eec577e0170a28ce77b5f210815b68e1e58ea429d01e6b`。
- 效果：所有虚拟屏每帧都参与合成（等价于 `divisor==1` 时的行为，AOSP 里 mAdjustedRefreshRate==pacesetter 时也是这样），Edge 不再被饿死。
- 代价：120 Hz 期间两块虚拟屏都按 120/s 合成（原本 36氪 也是 120/s，只是 Edge 被跳过）；120 Hz 仅在触摸 boost 的几秒内存在，功耗影响有限。

模块目录结构（`tools/ksu-module/starv_vds_gate_fix/`）：

```
starv_vds_gate_fix/
├── module.prop
├── post-fs-data.sh                 # 开机 chcon + bind mount 覆盖 /system_ext/lib64/libsurfaceflinger.so
├── patch_libsurfaceflinger.py      # 用设备原库生成补丁库（二进制不入库）
└── files/libsurfaceflinger.so      # 本地生成后放这里
```

安装步骤（手机已 root / KernelSU）：

```bash
# 1. 从手机原库生成补丁库（在电脑上）
adb exec-out su -c 'cat /system_ext/lib64/libsurfaceflinger.so' > libsurfaceflinger.orig.so
python3 patch_libsurfaceflinger.py libsurfaceflinger.orig.so libsurfaceflinger.so
#    期望输出 output sha256: 81cee714...d01e6b

# 2. 组装并推送模块
#    把 libsurfaceflinger.so 放到 starv_vds_gate_fix/files/ 下
adb push starv_vds_gate_fix /data/local/tmp/
adb shell su -c 'cp -r /data/local/tmp/starv_vds_gate_fix /data/adb/modules/ && chown -R 0:0 /data/adb/modules/starv_vds_gate_fix && chmod 755 /data/adb/modules/starv_vds_gate_fix/post-fs-data.sh'

# 3. 重启后生效（post-fs-data 阶段在 surfaceflinger 启动前完成 bind mount）
```

不想重启的临时生效方式（本次调试实际用的）：

```bash
adb push libsurfaceflinger.so /data/local/tmp/libsf_patched.so
adb shell su -c 'chmod 644 /data/local/tmp/libsf_patched.so; chcon u:object_r:system_lib_file:s0 /data/local/tmp/libsf_patched.so; mount --bind /data/local/tmp/libsf_patched.so /system_ext/lib64/libsurfaceflinger.so; setprop ctl.restart surfaceflinger'
# 注意：HyperOS 上单独重启 SF 会连带 system_server / zygote 重启一次（约 30–60 秒恢复，无线调试可能短暂掉线后自连）
```

验证：

```bash
adb shell su -c 'dd if=/system_ext/lib64/libsurfaceflinger.so bs=1 skip=$((0x511cd8)) count=4 2>/dev/null | od -An -tx1'   # 期望 1d 00 00 14
adb shell su -c 'P=$(pidof surfaceflinger); grep libsurfaceflinger.so /proc/$P/maps | head -2'                          # 新 SF 进程映射补丁库 inode
# 插上眼镜、开两个窗口、按住内屏保持 120Hz，再抓 trace：
adb shell su -c 'atrace -t 3 -b 16384 gfx > /data/local/tmp/t.txt'
adb shell su -c 'grep -c "present for Pocket XR: Edge" /data/local/tmp/t.txt'                                             # 期望 > 0（之前是 0）
```

回滚：

```bash
adb shell su -c 'rm -rf /data/adb/modules/starv_vds_gate_fix'      # 重启恢复原版
# 临时挂载场景：adb shell su -c 'umount /system_ext/lib64/libsurfaceflinger.so; setprop ctl.restart surfaceflinger'
# 开机异常时可在开机时按住音量下用 KernelSU 安全模式跳过所有模块
```

## 备注

- 本修复针对当前 HyperOS 4 构建的 `libsurfaceflinger.so`（sha256 `14dfd52d…0f4ea6`）；系统 OTA 升级后需用新库重新生成补丁（`patch_libsurfaceflinger.py` 会校验原始 4 字节，不匹配会拒绝）。
- 临时挂载方式在 init 命名空间生效（`/proc/1/mountinfo` 可见 `shared:70`，zygote 为其 slave），`setprop ctl.restart surfaceflinger` 后新 SF 进程实测已映射补丁库（maps inode 与 `/data/local/tmp/libsf_patched.so` 相同），系统无 FATAL / SF 报错。
- 眼镜当前已断开（`dumpsys display` 只有内屏与背屏），120 Hz + 双虚拟屏的端到端验证需插上眼镜后按上面「验证」一节复查。
