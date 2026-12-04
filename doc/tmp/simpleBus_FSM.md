# C4 SimpleBus：一次取指的两次握手

先沿着一条指令看两个上升沿。第一个沿上，`reqValid && reqReady` 成立（下文记作 `reqFire`），MEM 接走地址。第二个沿上，`respValid && respReady` 成立（`respFire`），IFU 接走指令。两个沿之间可以隔很多拍。发送方有数据就可以拉高 `valid`，无需等待 `ready`。一旦拉高，就要保持它和对应的数据，直到握手。讲义用 LSU 画的读时序也适用于取指。 [一生一芯 v26.07 C4 · 更普遍的存储器(2)](https://ysyx.oscc.cc/docs/2607/c/4.html#更普遍的存储器-2)

**你现在的 IFU 两态可以保留。** 每个取指端口最多有一笔未完成请求，IFU 又直接把指令交给 IDU。这样，`pcReg` 可以一直保存这笔请求的 PC，MEM 的响应寄存器可以一直保存指令，直到 IDU 接走。MEM 建议用三态，把接请求、访问存储器、保持响应分开。中间的访问态是为了看清讲义里的访存延迟，协议本身没有规定固定拍数。

## IFU.scala：哪一拍才能更新 PC？

```mermaid
stateDiagram-v2
    [*] --> s_req
    s_req --> s_req: reqFire
    s_req --> s_wait_resp: reqFire
    s_wait_resp --> s_wait_resp: respFire
    s_wait_resp --> s_req: respFire，更新 PC
```

在 `s_req`，IFU 持续发送同一个取指地址，直到 MEM 接收请求。在 `s_wait_resp`，IFU 将下游的 `out.ready` 传给 MEM，将 MEM 的 `respValid` 传给下游。因此 `respFire == io.out.fire`。如果 IDU 暂停，IFU 仍然让 IDU 看见有效指令，MEM 负责保持指令，PC 也要停在原值。

下面是 `IFU` 类中从 `pcReg` 开始的关键逻辑。当前 `NPC.scala` 的重定向来自同一条指令的组合 EXU 结果，所以在 `io.out.fire` 的沿采样目标地址即可。以后若 EXU 能在别的周期送回重定向，需要另行处理已经发出的取指请求。

```scala
val pcReg = RegInit(0x80000000L.U(32.W))
val s_req :: s_wait_resp :: Nil = Enum(2)
val state = RegInit(s_req)

state := MuxLookup(state, s_req)(Seq(
  s_req       -> Mux(io.mem.reqValid && io.mem.reqReady, s_wait_resp, s_req),
  s_wait_resp -> Mux(io.mem.respValid && io.mem.respReady, s_req, s_wait_resp)
))

io.mem.clk       := clock
io.mem.rst       := reset.asBool
io.mem.reqValid  := state === s_req && !reset.asBool
io.mem.respReady := state === s_wait_resp && io.out.ready && !reset.asBool
io.mem.addr      := pcReg
io.mem.wen       := false.B
io.mem.wdata     := 0.U
io.mem.wmask     := 0.U

io.out.valid     := state === s_wait_resp && io.mem.respValid && !reset.asBool
io.out.bits.pc   := pcReg
io.out.bits.inst := io.mem.rdata

when(io.out.fire) {
  pcReg := Mux(io.redirect, io.redirect_target, pcReg + 4.U)
}
```

## MEM.sv：哪一拍访问内存，谁保存返回值？

```mermaid
stateDiagram-v2
    [*] --> s_idle
    s_idle --> s_idle: reqFire = 0
    s_idle --> s_access: reqFire，锁存请求
    s_access --> s_access: wait_counter > 0，计数减 1
    s_access --> s_resp: wait_counter == 0，执行一次读写
    s_resp --> s_resp: respReady = 0，保持 respValid 和 rdata
    s_resp --> s_idle: respFire
```

在 `reqFire` 的沿锁存 `addr / wen / wdata / wmask`，因为这个沿过后主机就可以改变这些线。在 `s_access` 的结束沿，只用锁存值执行一次 DPI 读或写。随后 `s_resp` 拉高 `respValid`，哪怕 `respReady` 一直为 0。读要保持 `rdata`，写也要回一个完成响应。比如写串口时，CPU 晚三拍接收响应也只应打印一个字符。

三段依次更新状态寄存器、计算下一状态、驱动输出并保存数据。在 `s_resp` 中，复位解除时 `respValid` 已经为 1，因此判断 `respReady` 就能决定何时回到 `s_idle`。

用下面的片段替换 `npc-chisel/src/main/MEM/MEM.sv` 中 DPI 声明之后的状态和读写逻辑。保留原来的 DPI 声明与仿真保护，保留 `rdata` 的寄存器输出声明，删掉文件开头的空状态宏。`error` 在本握手练习中固定为 0。

```systemverilog
parameter logic [1:0] s_idle   = 2'b00;
parameter logic [1:0] s_access = 2'b01;
parameter logic [1:0] s_resp   = 2'b10;

logic [1:0]  state, next_state;
logic [31:0] addr_q, wdata_q;
logic [3:0]  wmask_q;
logic        wen_q;

// 1. State register
always_ff @(posedge clk) begin
  if (rst) state <= s_idle;
  else     state <= next_state;
end

// 2. Next-state logic
always_comb begin
  next_state = state;
  case (state)
    s_idle:   if (reqValid && reqReady) next_state = s_access;
    s_access: next_state = s_resp;
    s_resp:   if (respReady) next_state = s_idle;
    default:  next_state = s_idle;
  endcase
end

// 3. Outputs and datapath
assign reqReady  = (state == s_idle) && !rst;
assign respValid = (state == s_resp) && !rst;
assign error     = 1'b0;

always_ff @(posedge clk) begin
  if (rst) begin
    rdata <= '0;
  end else if (reqValid && reqReady) begin
    addr_q  <= addr;
    wen_q   <= wen;
    wdata_q <= wdata;
    wmask_q <= wmask;
  end else if (state == s_access) begin
    if (wen_q) begin
      pmem_write(addr_q, wdata_q, {4'b0, wmask_q});
      rdata <= '0;
    end else begin
      rdata <= pmem_read(addr_q);
    end
  end
end
```

现有的 `assign rdata = pmem_read(addr)` 会让返回值跟随当前地址。例如读 RTC 时，同一笔请求的结果还可能随时间变化。`if (wen) pmem_write(...)` 则会在 `wen` 连续拉高时重复写。图中的 `s_access` 只停一拍，同时消除了这两个问题。如果以后用计数器模拟更慢的 MEM，只在计数结束、即将离开 `s_access` 的那个沿执行 DPI。

接线时注意两处。SV 的 `rst` 端口声明末尾缺逗号，Chisel 的 `MemIO` 也需要增加 `val rst = Input(Bool())`。按现有的 `clk` 走线，IFU 和 LSU 各自驱动 `io.mem.rst := reset.asBool`，两端用同一复位。另一个数据端口的 LSU 目前仍按单周期访问写成，接同一个 MEM 时也需要驱动 `reqValid/respReady`，并等响应握手后才交付 load/store；其中 `wen` 是请求的一部分，要和写地址一起保持。

## 对照讲义看波形

下表每行是**上升沿之前**的信号，最后一列是该沿的动作。设取指地址为 A，对应指令为 I。为了重现讲义中两端都等待的例子，测试台可用同一个使能位挡住请求：将 IFU 发往 MEM 的 `reqValid` 和 MEM 返回 IFU 的 `reqReady` 分别与使能位相与。第 1 拍关闭，第 2 拍放行，两端就会在同一个沿确认接收。测试台模拟 IDU，到第 5 拍才拉高 `IFU.io.out.ready`。表中是 IFU 端看到的信号。正常运行时 MEM 空闲即可接请求，下游若已就绪，响应也可以在有效的第一拍完成。

| 沿 | IFU / MEM | reqValid / reqReady | respValid / respReady | 该沿的动作 |
|---|---|---|---|---|
| 1 | s_req / s_idle | 1 / 0 | 0 / 0 | IFU 保持 A |
| 2 | s_req / s_idle | 1 / 1 | 0 / 0 | MEM 锁存 A，IFU 进入等待 |
| 3 | s_wait_resp / s_access | 0 / 0 | 0 / 0 | MEM 读 A，将 I 写进 `rdata` |
| 4 | s_wait_resp / s_resp | 0 / 0 | 1 / 0 | IDU 暂停，`out.valid=1`，保持 (A, I) |
| 5 | s_wait_resp / s_resp | 0 / 0 | 1 / 1 | IDU 接走 (A, I)，PC 在此沿更新 |
| 6 | s_req / s_idle | 1 / 1 | 0 / 0 | MEM 可以接收新的 PC |

同样读这张表，如果是写事务，第 2 个沿锁存写地址、数据和掩码，第 3 个沿执行写，第 5 个沿接收完成响应；写响应的 `rdata` 无需使用。

公开的 AXI4-Lite 实现里也能看到同样的响应保持逻辑。看 `easyaxil.v` 的 `SIMPLE_READS`、`axil_read_valid` 和 `axil_read_data`：地址握手后置起读响应，`RVALID=1 && RREADY=0` 时保留返回值。这里的 SimpleBus 取用这条读通道规则，写地址、写数据和掩码仍在同一次请求握手传送。 [ZipCPU/wb2axip · easyaxil.v](https://github.com/ZipCPU/wb2axip/blob/2e8d3bc2d26ddc33d1881022a2a2b9d3f0c16b9b/rtl/easyaxil.v#L212-L290)

上述 IFU 和 MEM 片段已通过独立 Verilator 联合仿真，覆盖请求等待、响应等待、跳转、顺序 PC，以及改变请求总线后仍按原地址和掩码只写一次。

**自己试一次：** 选一条跳转指令，在 IFU 单测里把 `io.out.ready` 多压低三拍。先预测每拍的 `respValid / rdata / pcReg`，再对波形。等待中三者都应保持，放行的那个沿只出现一次 `respFire`，下一个请求的地址应等于跳转目标。要单独验证 MEM，可以在读请求握手后立刻把总线地址从 A 换成 B，检查返回值仍来自 A。
