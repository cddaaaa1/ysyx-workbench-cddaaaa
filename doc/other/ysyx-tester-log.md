### 2026-12-11 · C4 总线测试

在临时工作副本根目录执行，`AM_HOME`、`NPC_HOME` 分别指向副本内的 `abstract-machine`、`npc-chisel`。复用已生成的 RTL，重新构建仿真器和程序镜像。以下回归均关闭 DiffTest。

- command：`make -C my-test/asm TEST=prog_sb WAVE=1 ITRACE=0 DIFFTEST=0 MAXCYCLE=2048 run`
- result：PASS
- summary：269 ns 字节写握手，WSTRB=0010；277 ns 返回 OKAY，305 ns 整字读回 0x1234ab78，最终 GOOD TRAP。

- command：`make -C am-kernels/tests/cpu-tests ARCH=riscv32e-npc ITRACE=0 DIFFTEST=0 MAXCYCLE=20000000 run`
- result：PASS
- summary：35 项 GOOD TRAP；负对照 wrong 主动返回 1，得到预期的 BAD TRAP。

- command：`make -C riscv-tests TEST_ISA=i ARCH=riscv32e-npc ITRACE=0 DIFFTEST=0 MAXCYCLE=20000000 run`
- result：PASS
- summary：38/38 项 GOOD TRAP；首次临时副本缺少 isa/rv64ui 源文件，补齐后全组复跑通过。

- command：`make -C riscv-arch-test TEST_ISA=E ARCH=riscv32e-npc ITRACE=0 DIFFTEST=0 MAXCYCLE=20000000 run`
- result：PASS
- summary：37/37 项 GOOD TRAP，按仓库测试入口判定，未单独比对参考签名。

- command：`make -C am-kernels/benchmarks/microbench mainargs=test ARCH=riscv32e-npc ITRACE=0 DIFFTEST=0 MAXCYCLE=20000000 run`
- result：PASS
- summary：10 个子项均通过，输出 MicroBench PASS 和 GOOD TRAP，共 5,018,741 周期。

### 2026-12-15 · B1 异常处理与上下文切换

从各临时工作副本的根目录执行，按平台将 `AM_HOME`、`NPC_HOME`、`NEMU_HOME` 指向副本中的 `abstract-machine`、`npc-chisel`、`nemu`。四个循环程序在观察到下列预期输出后主动停止。

- case：`make -C my-test/c TEST=csr ARCH=riscv32e-npc BATCH=1 WAVE= DIFFTEST=0 ITRACE=0 MTRACE=0 run`
- result：PASS
- summary：NPC 读出预期的 mvendorid=0x79737978、marchid=0x18e4248、mepc=0x80000060，mcycle 从 5868355 增至 11740256。

- case：`make -C my-test/asm TEST=ecall_mret DIFFTEST=1 WAVE=1 BATCH=1 ITRACE=0 MTRACE=0 MAXCYCLE=10000 run`
- result：FAIL
- summary：此轮在临时副本从当前源码重建了参考库。NPC 与该库对 pc 的字段偏移分别为 128 和 144 字节，首次参考取指地址 0x5f439480 越界，已执行 0 条指令，波形为空。

- case（复核用户环境，沿用上述临时仿真器）：`NPC_VCD=/tmp/ysyx-b1-ref-check-Ij1t7o/ecall_mret.vcd timeout 10s stdbuf -o0 -e0 /tmp/ysyx-b1-trap-HVWGgW/npc-chisel/build/sim/sim-TOP -b --diff="$NPC_HOME/../nemu/build/riscv32-nemu-interpreter-so" "$NPC_HOME/../my-test/asm/build/ecall_mret.bin"`
- result：FAIL
- summary：加载工作区已有参考库后，PC 偏移为 128，前两条指令通过；第三条 `csrw mtvec,t0`（0x80000008）触发 NEMU invalid opcode，尚未执行到 ecall。

- case：`make -C am-kernels/tests/am-tests mainargs=i ARCH=riscv32e-npc BATCH=1 WAVE= DIFFTEST=0 ITRACE=0 MTRACE=0 run`
- result：PASS
- summary：NPC 打印说明行后连续输出三个 y，三次 yield 均进入事件处理函数。

- case：`make -C am-kernels/tests/am-tests ARCH=riscv32e-nemu mainargs=i run`
- result：PASS
- summary：独立 RV32E NEMU 连续三次进入处理函数并输出 y，每次 mcause=11，mepc=0x8000170c 与 ecall 的反汇编地址一致。

- case：`make -C am-kernels/kernels/yield-os ARCH=riscv32e-npc BATCH=1 WAVE= DIFFTEST=0 ITRACE=0 MTRACE=0 run`
- result：PASS
- summary：NPC 串口输出 ABAB，两个执行上下文各恢复运行至少一次。

### 2026-12-15 · B1 补齐 NPC 的 CSR 字段后复测

使用工作区现有的 32 GPR NEMU 参考库，PC 偏移为 144 字节。当前 NEMU 配置为 RV32E，重新构建时需核对寄存器布局。

- case：`make -C my-test/asm TEST=ecall_mret DIFFTEST=1 WAVE=1 BATCH=1 ITRACE=0 MTRACE=0 MAXCYCLE=10000 git_commit= VCD=/tmp/ecall_mret.vcd run`（本次 VCD 保存于 `/tmp/ysyx-b1-csr-diff-EgbrWe/ecall_mret.vcd`）
- result：PASS
- summary：NPC 与 NEMU 均在 0x80000014 报告 GOOD TRAP，17 条指令、137 个 NPC 周期。波形中 mcause=11，mepc 从 0x80000010 更新为 0x80000014，mret 返回该地址。

### 2026-12-15 · RV32E 双端重编后复测 B1 自陷

保留 `CONFIG_RVE=y`，用 `make -C nemu app` 重编参考库。NPC 和 NEMU 各有 16 个 GPR，四个 CSR 之后的 PC 偏移同为 80 字节。

- case：`make -C my-test/asm TEST=ecall_mret DIFFTEST=1 WAVE=1 BATCH=1 ITRACE=0 MTRACE=0 MAXCYCLE=10000 run`
- result：PASS
- summary：NPC 与 NEMU 在 0x80000014 报告 GOOD TRAP，执行 17 条指令，NPC 用时 137 个周期。
