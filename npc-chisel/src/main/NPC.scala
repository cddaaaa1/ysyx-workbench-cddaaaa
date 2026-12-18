package npc

import chisel3._

class ysyx_22040000(platform: Platform) extends Module {
  val io = IO(new Bundle {
    val interrupt = Input(Bool())
    val master    = new AXI4Master
    val slave     = new AXI4Slave
  })

  dontTouch(io)

  val ifu = Module(new IFU(platform.resetPc))
  val idu = Module(new IDU)
  val exu = Module(new EXU)
  val lsu = Module(new LSU(platform))
  val wbu = Module(new WBU)
  val gpr = Module(new GPR)
  val csr = Module(new CSR)

  val arbiter = Module(new Arbiter)
  arbiter.io.ifu <> ifu.io.imem
  arbiter.io.lsu <> lsu.io.dmem
  io.master <> arbiter.io.master
  io.slave.setSlaveDefaults()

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
