package npc

import chisel3._

class TOP extends Module {
  val npc     = Module(new NPC)
  val arbiter = Module(new Arbiter)
  val xbar    = Module(new Xbar)
  val uart    = Module(new UART)
  val mem     = Module(new MEM)

  npc.io.imem           :<>= arbiter.io.ifu
  npc.io.dmem           :<>= arbiter.io.lsu
  arbiter.io.downstream :<>= xbar.io.upstream
  xbar.io.uart          :<>= uart.io
  xbar.io.mem           :<>= mem.io

  uart.clk := clock
  uart.rst := reset.asBool
  mem.clk  := clock
  mem.rst  := reset.asBool
}
