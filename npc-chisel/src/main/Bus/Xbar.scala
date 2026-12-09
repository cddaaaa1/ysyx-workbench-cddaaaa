package npc

import chisel3._
import chisel3.util._

class Xbar extends Module {
  val io = IO(new Bundle {
    val upstream = new AXI4Lite
    val uart     = Flipped(new AXI4Lite)
    val mem      = Flipped(new AXI4Lite)
    val clint    = Flipped(new AXI4Lite)
  })

  val s_idle :: s_uart_read :: s_uart_write :: s_mem_read :: s_mem_write :: s_clint_read :: s_clint_write :: Nil = Enum(7)
  val state = RegInit(s_idle)

  val awaddr = io.upstream.awaddr
  val araddr = io.upstream.araddr

  val isUartRead   = io.upstream.arvalid && araddr >= "h1000_0000".U && araddr <= "h1000_0fff".U
  val isUartWrite  = io.upstream.awvalid && awaddr >= "h1000_0000".U && awaddr <= "h1000_0fff".U
  val isMemRead    = io.upstream.arvalid && araddr >= "h8000_0000".U && araddr <= "h80ff_ffff".U
  val isMemWrite   = io.upstream.awvalid && awaddr >= "h8000_0000".U && awaddr <= "h80ff_ffff".U
  val isClintRead  = io.upstream.arvalid && ((araddr === "h2000_0000".U) || (araddr === "h2000_0004".U))
  val isClintWrite = io.upstream.awvalid && ((awaddr === "h2000_0000".U) || (awaddr === "h2000_0004".U))

  val grant = MuxCase(s_idle, Seq(
    isUartWrite  -> s_uart_write,
    isMemWrite   -> s_mem_write,
    isClintWrite -> s_clint_write,
    isUartRead   -> s_uart_read,
    isMemRead    -> s_mem_read,
    isClintRead  -> s_clint_read
  ))

  val readDone  = io.upstream.rvalid && io.upstream.rready
  val writeDone = io.upstream.bvalid && io.upstream.bready

  state := MuxLookup(state, s_idle)(Seq(
    s_idle        -> grant,
    s_uart_read   -> Mux(readDone,  s_idle, s_uart_read),
    s_uart_write  -> Mux(writeDone, s_idle, s_uart_write),
    s_mem_read    -> Mux(readDone,  s_idle, s_mem_read),
    s_mem_write   -> Mux(writeDone, s_idle, s_mem_write),
    s_clint_read  -> Mux(readDone,  s_idle, s_clint_read),
    s_clint_write -> Mux(writeDone, s_idle, s_clint_write)
  ))

  io.upstream.setSlaveDefaults()
  io.uart.setMasterDefaults()
  io.mem.setMasterDefaults()
  io.clint.setMasterDefaults()

  switch(state) {
    is(s_uart_read)   { AXI4LiteConnect.connectRead(io.upstream, io.uart) }
    is(s_uart_write)  { AXI4LiteConnect.connectWrite(io.upstream, io.uart) }
    is(s_mem_read)    { AXI4LiteConnect.connectRead(io.upstream, io.mem) }
    is(s_mem_write)   { AXI4LiteConnect.connectWrite(io.upstream, io.mem) }
    is(s_clint_read)  { AXI4LiteConnect.connectRead(io.upstream, io.clint) }
    is(s_clint_write) { AXI4LiteConnect.connectWrite(io.upstream, io.clint) }
  }
}
