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
