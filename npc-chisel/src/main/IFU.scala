package npc

import chisel3._
import chisel3.util._

class IfuOut extends Bundle {
  val inst = UInt(32.W)
  val pc   = UInt(32.W)
}

class IFU extends Module {
  val io = IO(new Bundle {
    val out = Decoupled(new IfuOut)
    val imem = Flipped(new AXI4Lite)

    val redirect        = Input(Bool())
    val redirect_target = Input(UInt(32.W))
  })

  val nextPc = Wire(UInt(32.W))
  val pcReg  = RegEnable(nextPc, 0x80000000L.U(32.W), io.out.fire)
  nextPc    := Mux(io.redirect, io.redirect_target, pcReg + 4.U)

  val s_req :: s_wait_resp :: s_hold_inst :: Nil = Enum(3)
  val state = RegInit(s_req)
  val instReg = RegEnable(io.imem.rdata, io.imem.rvalid && io.imem.rready)

  state := MuxLookup(state, s_req)(Seq(
    s_req       -> Mux(io.imem.arvalid && io.imem.arready, s_wait_resp, s_req),
    s_wait_resp -> Mux(io.imem.rvalid && io.imem.rready, s_hold_inst, s_wait_resp),
    s_hold_inst -> Mux(io.out.fire, s_req, s_hold_inst)
  ))

  val fetchEnabled = RegInit(false.B)
  fetchEnabled     := true.B
  
  io.imem.clk     := clock
  io.imem.rst     := reset.asBool
  io.imem.araddr  := pcReg
  io.imem.arvalid := state === s_req && fetchEnabled && !reset.asBool
  io.imem.rready  := state === s_wait_resp && !reset.asBool

  io.imem.awaddr  := 0.U
  io.imem.awvalid := false.B
  io.imem.wdata   := 0.U
  io.imem.wstrb   := 0.U
  io.imem.wvalid  := false.B
  io.imem.bready  := false.B

  io.out.valid     := state === s_hold_inst && !reset.asBool
  io.out.bits.pc   := pcReg
  io.out.bits.inst := instReg
}
