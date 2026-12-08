package npc

import chisel3._

class TOP extends Module {
  val npc  = Module(new NPC)
  val mem = Module(new MEM)
  val arbiter = Module(new Arbiter)

  npc.io.imem    :<>= arbiter.io.ifu
  npc.io.dmem    :<>= arbiter.io.lsu
  arbiter.io.mem :<>= mem.io
  mem.clk := clock
  mem.rst := reset.asBool
}
