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

### 2026-12-21 · riscv32e-npc AM 启动短回归

从临时工作副本执行，先运行 `source /tmp/rv32e-short-7Sqs9c/env.sh`。RTL 和 AM 从当前源码冷构建。探针镜像的 .data 共 512 字节，与 ELF 一致；.bss 共 272 字节，在镜像中全部为零。原始输出和完整命令在副本的 logs/。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C my-test/asm TEST=ecall_mret run`
- result：FAIL
- summary：工作区现有 NEMU 参考库启用了 CONFIG_YSYXSOC，向参考端复制独立 NPC 镜像时地址 0x80000000 越界；同一批 DiffTest 用例均阻塞在初始化。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C am-kernels/tests/cpu-tests run`
- result：PASS
- summary：35 个正例 GOOD TRAP，wrong 返回 1 并触发 BAD TRAP，36 项均符合预期。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C riscv-tests TEST_ISA=i run`
- result：PASS
- summary：38 个 I 组用例逐项 PASS 和 GOOD TRAP；按套件默认排除 fence_i、ma_data。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C riscv-arch-test TEST_ISA=E run`
- result：PASS
- summary：37 个 E 组用例逐项 PASS 和 GOOD TRAP；未与外部参考签名文件比对。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C am-kernels/tests/alu-tests run`
- result：PASS
- summary：生成的整数 ALU 测试 GOOD TRAP。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C am-kernels/benchmarks/microbench mainargs=test run`
- result：PASS
- summary：test 的 10 个子项均 Passed，最终 MicroBench PASS 和 GOOD TRAP。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C my-test/asm TEST=ecall_mret run`
- result：PASS
- summary：ecall/mret 在 137 周期后 GOOD TRAP。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C my-test/asm TEST=prog_sb run`
- result：PASS
- summary：prog_sb 在 93 周期后 GOOD TRAP。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C am-kernels/tests/am-tests mainargs=H run`
- result：PASS
- summary：打印 AM 测试菜单，GOOD TRAP。

- case：`python3 observe.py 'Input device test skipped\.' make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C am-kernels/tests/am-tests mainargs=d run`
- result：PASS
- summary：仅观察到堆范围及输入设备跳过提示即停止，未覆盖后续 GPU 和存储。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C probe mainargs=boot-rtc run`
- result：PASS
- summary：全局初值、零值、全局写回、栈、堆首尾、mainargs 均通过，串口输出 RTC=10->20，GOOD TRAP。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C am-kernels/tests/am-tests mainargs=h run`
- result：PASS
- summary：串口打印 10 行 Hello，GOOD TRAP。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C my-test/c TEST=printf run`
- result：PASS
- summary：格式及返回值断言全部通过，输出 printf test passed 和 GOOD TRAP。

- case：`python3 observe.py 'y = yield\r?\nyyy' make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C am-kernels/tests/am-tests mainargs=i run`
- result：PASS
- summary：观察到连续三个 y 后停止。

- case：`python3 observe.py ABAB make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C am-kernels/kernels/yield-os run`
- result：PASS
- summary：观察到 ABAB 后停止。

- case：`python3 observe.py 'mcycle = [^\r\n]+\r?\nmcycle = [^\r\n]+\)' make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C my-test/c TEST=csr run`
- result：PASS
- summary：ID、mepc 符合预期，mcycle 从 5868643 增至 11740670。

- case：`python3 observe.py 'msh />' make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=0 -C bsp run`
- result：PASS
- summary：内核及 BSP 用本轮 AM 重编链接，复用 BSP 预集成应用对象；出现 Hello RISC-V! 和 msh /> 后停止。

### 2026-12-21 · 关闭 NEMU 的 CONFIG_YSYXSOC 后复测 DiffTest

先执行 `source /tmp/rv32e-short-7Sqs9c/env.sh`。使用工作区已关闭 SoC 映射的配置，在临时 NEMU 副本重新构建参考库。参考端 PMEM 为 0x80000000–0x87ffffff。原始输出保存在临时副本的 logs/ref-npc/。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C my-test/asm TEST=ecall_mret run`
- result：PASS
- summary：NPC 和 NEMU 均在 0x80000014 正常结束，17 条指令、137 个周期。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C my-test/asm TEST=prog_sb run`
- result：PASS
- summary：字节写用例正常结束，93 个周期。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C am-kernels/tests/cpu-tests run`
- result：PASS
- summary：35 个正例 GOOD TRAP，wrong 按预期 BAD TRAP（退出码 1）。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C riscv-tests TEST_ISA=i run`
- result：PASS
- summary：38 个 I 组用例全部通过。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C riscv-arch-test TEST_ISA=E run`
- result：PASS
- summary：37 个 E 组用例全部通过，未独立比对参考签名文件。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C am-kernels/tests/alu-tests run`
- result：PASS
- summary：整数 ALU 用例正常结束。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C am-kernels/benchmarks/microbench mainargs=test run`
- result：PASS
- summary：test 的 10 个子项通过，5,019,397 个周期。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C am-kernels/tests/am-tests mainargs=H run`
- result：PASS
- summary：打印 AM 测试菜单，正常结束。

- case：`python3 observe.py 'Input device test skipped\.' make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C am-kernels/tests/am-tests mainargs=d run`
- result：PASS
- summary：在打印堆范围及输入设备跳过提示后按计划停止。GPU 和存储未覆盖。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C probe mainargs=boot-rtc run`
- result：PASS
- summary：启动、全局写回、栈、堆、mainargs、UART 及 RTC 探针通过，RTC 从 10 增至 20 µs。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C am-kernels/tests/am-tests mainargs=h run`
- result：PASS
- summary：串口打印 10 行 Hello 后正常结束。

- case：`make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C my-test/c TEST=printf run`
- result：PASS
- summary：输出 printf test passed 并正常结束。

- case：`python3 observe.py 'y = yield\r?\nyyy' make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C am-kernels/tests/am-tests mainargs=i run`
- result：PASS
- summary：连续观察到三个 y 后停止。

- case：`python3 observe.py ABAB make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C am-kernels/kernels/yield-os run`
- result：PASS
- summary：观察到 ABAB 后停止。

- case：`python3 observe.py 'mcycle = [^\r\n]+\r?\nmcycle = [^\r\n]+\)' make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C my-test/c TEST=csr run`
- result：FAIL
- summary：在 PC 0x8000001c 读取 mvendorid 时，NEMU 报 unsupported CSR address: 0xf11。

- case：`python3 observe.py 'msh />' make -s ARCH=riscv32e-npc BATCH=1 ITRACE=0 MTRACE=0 WAVE= MAXCYCLE=50000000 DIFFTEST=1 -C bsp run`
- result：PASS
- summary：复用上轮链接的 RT-Thread 镜像，观察到 Hello RISC-V! 和 msh /> 后停止。
