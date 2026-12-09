package npc

import chisel3._
import chisel3.util._

class Xbar extends Module {
  val io = IO(new Bundle {
    val upstream = new AXI4Lite
    val uart     = Flipped(new AXI4Lite)
    val mem      = Flipped(new AXI4Lite)
  })

  val s_idle :: s_uart_read :: s_uart_write :: s_mem_read :: s_mem_write :: Nil = Enum(5)
  val state = RegInit(s_idle)

  val awaddr = io.upstream.awaddr
  val araddr = io.upstream.araddr

  val isUartRead  = io.upstream.arvalid && araddr >= "h1000_0000".U && araddr <= "h1000_0fff".U
  val isUartWrite = io.upstream.awvalid && awaddr >= "h1000_0000".U && awaddr <= "h1000_0fff".U
  val isMemRead   = io.upstream.arvalid && araddr >= "h8000_0000".U && araddr <= "h80ff_ffff".U
  val isMemWrite  = io.upstream.awvalid && awaddr >= "h8000_0000".U && awaddr <= "h80ff_ffff".U

  val grant = MuxCase(s_idle, Seq(
    isUartWrite -> s_uart_write,
    isMemWrite  -> s_mem_write,
    isUartRead  -> s_uart_read,
    isMemRead   -> s_mem_read
  ))

  state := MuxLookup(state, s_idle)(Seq(
    s_idle       -> grant,
    s_uart_read  -> Mux(io.upstream.rvalid && io.upstream.rready, s_idle, s_uart_read),
    s_uart_write -> Mux(io.upstream.bvalid && io.upstream.bready, s_idle, s_uart_write),
    s_mem_read   -> Mux(io.upstream.rvalid && io.upstream.rready, s_idle, s_mem_read),
    s_mem_write  -> Mux(io.upstream.bvalid && io.upstream.bready, s_idle, s_mem_write)
  ))

  io.upstream.setSlaveDefaults()
  io.uart.setMasterDefaults()
  io.mem.setMasterDefaults()

  switch(state) {
    is(s_uart_read)  { AXI4LiteConnect.connectRead(io.upstream, io.uart) }
    is(s_uart_write) { AXI4LiteConnect.connectWrite(io.upstream, io.uart) }
    is(s_mem_read)   { AXI4LiteConnect.connectRead(io.upstream, io.mem) }
    is(s_mem_write)  { AXI4LiteConnect.connectWrite(io.upstream, io.mem) }
  }
}
