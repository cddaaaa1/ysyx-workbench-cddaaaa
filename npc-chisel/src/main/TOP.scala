package npc

import chisel3._

class TOP(resetPc: Long) extends Module {
  val npc     = Module(new ysyx_22040000(resetPc))
  val xbar    = Module(new Xbar)
  val uart    = Module(new UART)
  val mem     = Module(new MEM)
  val clint   = Module(new CLINT)

  npc.io.interrupt := DontCare
  npc.io.slave     := DontCare
  npc.io.master <> xbar.io.slave
  xbar.io.uart  <> uart.io
  xbar.io.mem   <> mem.io
  xbar.io.clint <> clint.io

  uart.clk  := clock
  uart.rst  := reset.asBool
  mem.clk   := clock
  mem.rst   := reset.asBool
  clint.clk := clock
  clint.rst := reset.asBool
}
