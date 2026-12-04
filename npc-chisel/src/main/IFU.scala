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
    val mem = Flipped(new MemIO)

    val redirect        = Input(Bool())
    val redirect_target = Input(UInt(32.W))
  })

  val nextPc = Wire(UInt(32.W))
  val pcReg  = RegEnable(nextPc, 0x80000000L.U(32.W), io.out.fire) 
  nextPc    := Mux(io.redirect, io.redirect_target, pcReg + 4.U)

  val s_req :: s_wait_resp :: Nil = Enum(2)
  val state = RegInit(s_req)
  state := MuxLookup(state, s_req)(Seq(
    s_req       -> Mux(io.mem.reqValid && io.mem.reqReady, s_wait_resp, s_req),
    s_wait_resp -> Mux(io.mem.respValid && io.mem.respReady, s_req, s_wait_resp)
  ))

  io.mem.clk       := clock
  io.mem.rst       := reset.asBool
  io.mem.reqValid  := state === s_req && !reset.asBool
  io.mem.respReady := state === s_wait_resp && io.out.ready && !reset.asBool
  io.mem.addr      := pcReg
  io.mem.wen       := false.B
  io.mem.wdata     := 0.U
  io.mem.wmask     := 0.U

  io.out.valid     := state === s_wait_resp && io.mem.respValid && !reset.asBool
  io.out.bits.pc   := pcReg
  io.out.bits.inst := io.mem.rdata
}
