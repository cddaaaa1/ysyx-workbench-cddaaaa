package npc

import chisel3._
import chisel3.util._

class Xbar extends Module {
  val io = IO(new Bundle {
    val slave    = new AXI4Slave
    val uart     = new AXI4Master
    val mem      = new AXI4Master
    val clint    = new AXI4Master
  })

  val s_idle :: s_uart_read :: s_uart_write :: s_mem_read :: s_mem_write :: s_clint_read :: s_clint_write :: Nil = Enum(7)
  val state = RegInit(s_idle)

  val awaddr = io.slave.awaddr
  val araddr = io.slave.araddr

  val isUartRead   = io.slave.arvalid && araddr >= "h1000_0000".U && araddr <= "h1000_0fff".U
  val isUartWrite  = io.slave.awvalid && awaddr >= "h1000_0000".U && awaddr <= "h1000_0fff".U
  val isMemRead    = io.slave.arvalid && araddr >= "h8000_0000".U && araddr <= "h80ff_ffff".U
  val isMemWrite   = io.slave.awvalid && awaddr >= "h8000_0000".U && awaddr <= "h80ff_ffff".U
  val isClintRead  = io.slave.arvalid && ((araddr === "h2000_0000".U) || (araddr === "h2000_0004".U))
  val isClintWrite = io.slave.awvalid && ((awaddr === "h2000_0000".U) || (awaddr === "h2000_0004".U))

  val grant = MuxCase(s_idle, Seq(
    isUartWrite  -> s_uart_write,
    isMemWrite   -> s_mem_write,
    isClintWrite -> s_clint_write,
    isUartRead   -> s_uart_read,
    isMemRead    -> s_mem_read,
    isClintRead  -> s_clint_read
  ))

  val readDone  = io.slave.rvalid && io.slave.rready
  val writeDone = io.slave.bvalid && io.slave.bready

  state := MuxLookup(state, s_idle)(Seq(
    s_idle        -> grant,
    s_uart_read   -> Mux(readDone,  s_idle, s_uart_read),
    s_uart_write  -> Mux(writeDone, s_idle, s_uart_write),
    s_mem_read    -> Mux(readDone,  s_idle, s_mem_read),
    s_mem_write   -> Mux(writeDone, s_idle, s_mem_write),
    s_clint_read  -> Mux(readDone,  s_idle, s_clint_read),
    s_clint_write -> Mux(writeDone, s_idle, s_clint_write)
  ))

  io.slave.setSlaveDefaults()
  io.uart.setMasterDefaults()
  io.mem.setMasterDefaults()
  io.clint.setMasterDefaults()

  switch(state) {
    is(s_uart_read)   { AXI4Connect.connectRead(io.uart, io.slave) }
    is(s_uart_write)  { AXI4Connect.connectWrite(io.uart, io.slave) }
    is(s_mem_read)    { AXI4Connect.connectRead(io.mem, io.slave) }
    is(s_mem_write)   { AXI4Connect.connectWrite(io.mem, io.slave) }
    is(s_clint_read)  { AXI4Connect.connectRead(io.clint, io.slave) }
    is(s_clint_write) { AXI4Connect.connectWrite(io.clint, io.slave) }
  }
}
