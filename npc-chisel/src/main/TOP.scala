package npc

import chisel3._

class TOP extends Module {
  val npc  = Module(new NPC)
  val imem = Module(new MEM)
  val dmem = Module(new MEM)

  imem.io <> npc.io.imem
  dmem.io <> npc.io.dmem
}
  