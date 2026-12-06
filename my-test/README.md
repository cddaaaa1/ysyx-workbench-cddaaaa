# my-test

C 用例放在 `my-test/c/tests/`，汇编用例放在 `my-test/asm/tests/`。在仓库根目录运行，用 `TEST` 选择同名用例。

## C 测试（AM + NEMU）

```sh
make -C my-test/c TEST=printf ARCH=riscv32-nemu run
make -C my-test/c TEST=iringbuf ARCH=riscv32-nemu mainargs=oob run
make -C my-test/c TEST=iringbuf ARCH=riscv32-nemu mainargs=abort run
```

`printf` 应打印 `printf test passed` 和 `HIT GOOD TRAP`。NEMU 开启 `CONFIG_ITRACE` 后，`iringbuf` 的越界写和非法指令两种用例都应报错，并打印最近 16 条指令。日志在 `my-test/c/build/nemu-log.txt`。

## 定向汇编（RV32E + NPC）

汇编 Makefile 固定使用 RV32E，并在调用 NPC 时传入 `ARCH=riscv32e-npc`，因此以下命令可省略 `ARCH`。

```sh
make -C my-test/asm TEST=prog_sb run
make -C my-test/asm TEST=prog_sb wave
gtkwave npc-chisel/dump.vcd npc-chisel/simplebus.gtkw
```

`prog_sb` 向偏移 1 写入 `0xab`，读回 `0x1234ab78` 时应报 `GOOD TRAP`。在 `my-test/asm/build/prog_sb.dump` 查 `<probe>` 的 PC，用它定位波形中的 `sb`。
