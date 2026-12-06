# my-test

## C 测试（AM + NEMU）

```sh
make -C my-test/c TEST=printf ARCH=riscv32-nemu run                   # 运行printf测试
make -C my-test/c TEST=iringbuf ARCH=riscv32-nemu mainargs=oob run    # iringbuf 测试
make -C my-test/c TEST=iringbuf ARCH=riscv32-nemu mainargs=abort run  
```

## 定向汇编（RV32E + NPC）

```sh
make -C my-test/asm TEST=prog_sb run WAVE=1                        # 运行测试并生成 prog_sb.vcd 波形
gtkwave my-test/asm/build/prog_sb.vcd my-test/gtkw/simplebus.gtkw  # 按 SimpleBus 布局查看波形
```
