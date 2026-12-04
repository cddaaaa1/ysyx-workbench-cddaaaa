# 用短汇编检查 NPC 功能与时序

### 1. 先写预期，再写汇编

每个用例只测一个行为。以 `sb` 为例，先在纸上写下预测：初值为 `0x12345678`，向偏移 1 写入 `0xab`，那么写请求的 `wmask` 应为 `0010`，`lw` 读回应为 `0x1234ab78`。

在 `npc/program/sb_lane.s` 写用例。以 `.text`、`.globl _start` 和入口标签 `_start:` 开头，把待观察的指令标成 `probe`。本例的关键片段如下。

```asm
    lla  a1, sample
    li   a2, 0xab
probe:
    sb   a2, 1(a1)
    lw   a3, 0(a1)
```

随后比较 `a3` 与预期值，相等时令 `a0=0`，不等时令 `a0=1`，两条路径都以 `ebreak` 结束。在最后一个 `ebreak` 后用 `.balign 4` 对齐，再放 `sample: .word 0x12345678`。

C4 原版 `prog_sb.bin` 用 `a1=20`，实际写 `0x15`、读 `0x14`。当前 NPC 的 PMEM 从 `0x80000000` 开始，两次访问都会报越界，而程序仍会报 `GOOD TRAP`。新用例通过标签取得 PMEM 内的地址，并用读回结果决定退出码。

### 2. 生成镜像，记下目标 PC

以下命令在仓库根目录执行。换用例时改 `name` 即可。

```bash
name=sb_lane
out="/tmp/npc-asm/$name"
mkdir -p "$out"
rv=riscv64-linux-gnu
"${rv}-as" -march=rv32e -mabi=ilp32e -o "$out/test.o" "npc/program/$name.s"
"${rv}-ld" -m elf32lriscv --no-relax -Ttext=0x80000000 -e _start -o "$out/test.elf" "$out/test.o"
"${rv}-objcopy" -O binary "$out/test.elf" "$out/test.bin"
"${rv}-objdump" -d -M no-aliases "$out/test.elf" > "$out/test.dump"
rg -A 2 '<probe>:' "$out/test.dump"
```

记下 `probe` 的 PC 和机器码。像 `lla` 这样的伪指令会展开，用链接后的反汇编才能和波形逐条对应。

### 3. 跑仿真，按 PC 找波形

```bash
make -C npc-chisel sim-wave ARCH=riscv32e-npc BATCH=1 ITRACE=1 MAXCYCLE=128 IMG="$out/test.bin"
gtkwave npc-chisel/dump.vcd npc-chisel/simplebus.gtkw
```

先看终端的退出码和越界提示，再用 `npc-chisel/build/sim/npc-log.txt` 对照反汇编中的提交顺序。若触发周期上限，用日志末尾已提交的 PC 找到最后的进展。

| 波形定位顺序 | 上升沿前核对什么 |
| --- | --- |
| IFU 取指 | 用 `ifu.pcReg` 找到目标 PC。在取指响应有效时核对 `io_mem_rdata` 与机器码。 |
| LSU 请求 | `reqValid && reqReady` 同为 1 的上升沿才接收请求。`sb` 应只握手一次，且 `addr=sample+1`、`wen=1`、`wmask=0010`、`wdata=0x0000ab00`。 |
| LSU 响应与 WBU 提交 | 等待期间目标 PC 保持，指令不提交。在 `respValid && respReady` 的上升沿检查该访存指令只提交一次。对随后的 `lw`，核对 `rdata=0x1234ab78`，以及 WBU 同拍写回 `a3`。 |

现有 GTKWave 布局已列出 IFU 和 LSU 信号。查看提交时，从 `TOP.top.npc.wbu` 补入 `commit`、`io_in_bits_pc`、`io_gpr_wen`、`io_gpr_waddr` 和 `io_gpr_wdata`。复用到 ALU 或分支用例时，可直接从取指查到写回值或下一条取指 PC。

**动手验证**　把 `sb` 的偏移从 1 改为 2，先保留旧预期跑一次，确认出现 `BAD TRAP`。再预测新的掩码和读回值，更新预期，重跑并在同一条指令的波形上核对。
