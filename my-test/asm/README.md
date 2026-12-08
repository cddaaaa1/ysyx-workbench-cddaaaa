# NPC 定向汇编测试

## 1. 为什么做定向测试

`cpu-tests` 指令多，在波形里定位某次访存费时。定向测试用几条汇编指令构造一个场景，预先算好结果，再按目标指令的 PC 检查时序。

例如 `prog_sb` 向偏移 1 写入 `0xab`。程序用 `lw` 检查整个字是否变为 `0x1234ab78`，波形用来核对写请求次数和字节掩码。

## 2. 测试链路

```text
my-test/
├── asm/
│   ├── tests/prog_sb.s       RV32E 汇编源码，入口为 _start
│   ├── Makefile              按 TEST 构建镜像，调用 $(NPC_HOME) 的 sim-run
│   └── build/
│       ├── prog_sb.elf       汇编、链接后的程序
│       ├── prog_sb.bin       从 ELF 导出，交给 NPC 执行
│       ├── prog_sb.dump      从 ELF 反汇编，查目标指令的 PC
│       └── prog_sb.vcd       WAVE=1 时由 NPC 生成
└── gtkw/axi4lite.gtkw        查看 AXI4-Lite 取指和访存的信号布局
```

## 3. 运行测试、查看波形

在仓库根目录执行，`NPC_HOME` 指向 `npc-chisel/`。

```sh
make -C my-test/asm TEST=prog_sb run                              # 运行自检，预期 GOOD TRAP
make -C my-test/asm TEST=prog_sb run WAVE=1                       # 运行并生成波形
rg -A 2 '<probe>:' my-test/asm/build/prog_sb.dump                 # 查 sb 和 lw 的 PC
gtkwave my-test/asm/build/prog_sb.vcd my-test/gtkw/axi4lite.gtkw  # 打开 AXI4-Lite 信号布局
```

在 `ifu.pcReg` 找到目标指令的 PC。在时钟上升沿检查 DMEM 各通道的 VALID 和 READY，两者都为 1 就是一次握手。

- `sb`（`0x8000000c`）的 AW 和 W 应各握手一次。`awaddr=0x80000031`，`wdata=0x0000ab00`，`wstrb=0010` 选中第 1 号字节。随后 B 握手，`bresp=00`。
- `lw`（`0x80000010`）在 AR 握手时给出 `araddr=0x80000030`，在 R 握手时读回 `rdata=0x1234ab78`，`rresp=00`。

展开 IFU/IMEM 分组可看取指和指令交付。展开 LSU/WBU 与 DMEM 内部分组，可对照发送侧的 `awSent`、`wSent` 和接收侧的 `have_aw`、`have_w`。

## 4. 编写新用例
