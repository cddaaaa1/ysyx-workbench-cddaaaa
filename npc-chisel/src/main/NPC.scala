package npc

import chisel3._

class NPC extends Module {
  val io = IO(new Bundle {
    val imem = Flipped(new AXI4Lite)
    val dmem = Flipped(new AXI4Lite)
  })

  val ifu = Module(new IFU)
  val idu = Module(new IDU)
  val exu = Module(new EXU)
  val lsu = Module(new LSU)
  val wbu = Module(new WBU)
  val gpr = Module(new GPR)
  val csr = Module(new CSR)

  io.imem <> ifu.io.imem
  io.dmem <> lsu.io.dmem

  idu.io.gpr :<>= gpr.io.read
  idu.io.csr :<>= csr.io.read

  idu.io.in  :<>= ifu.io.out
  exu.io.in  :<>= idu.io.out
  lsu.io.in  :<>= exu.io.out
  wbu.io.in  :<>= lsu.io.out
  wbu.io.a0    := gpr.io.a0
  gpr.io.write := wbu.io.gpr
  csr.io.write := wbu.io.csr_write
  csr.io.trap  := wbu.io.csr_trap

  ifu.io.redirect        := exu.io.out.bits.redirect
  ifu.io.redirect_target := exu.io.out.bits.redirect_target
}
