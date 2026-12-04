package npc

import chisel3._
import chisel3.util._
import npc.ControlCodes._

class LsuOut extends Bundle {
  val ctrl_signals = new Bundle {
    val wbu = new WBUCtrlSignals
  }
  val alu_result   = Output(UInt(32.W))
  val mem_rdata    = Output(UInt(32.W))
  val rd_idx       = Output(UInt(5.W))
  val pc           = Output(UInt(32.W))
  val inst         = Output(UInt(32.W))
  val is_ebreak    = Output(Bool())
}

class LSU extends Module {
  val io = IO(new Bundle {
    val in  = Flipped(Decoupled(new ExuOut))
    val out = Decoupled(new LsuOut)
    val mem = Flipped(new MemIO)
  })

  val byteOffset = io.in.bits.alu_result(1, 0)
  val halfOffset = byteOffset(1)
  val byteShift  = Cat(byteOffset, 0.U(3.W))
  val halfShift  = Cat(halfOffset, 0.U(4.W))

  val byteSize = 0.U(2.W)
  val halfSize = 1.U(2.W)
  val wordSize = 2.U(2.W)

  val size       = WireDefault(byteSize)
  val wdata      = WireDefault(0.U(32.W))
  val wmask      = WireDefault(0.U(4.W))
  val isLoad     = WireDefault(false.B)
  val isStore    = WireDefault(false.B)
  val signExtend = WireDefault(false.B)

  val readByte     = (io.mem.rdata >> byteShift)(7, 0)
  val readHalf     = (io.mem.rdata >> halfShift)(15, 0)
  val extendedByte = Cat(Fill(24, signExtend && readByte(7)), readByte)
  val extendedHalf = Cat(Fill(16, signExtend && readHalf(15)), readHalf)
  val rdata        = MuxLookup(size, extendedByte)(Seq(
    byteSize -> extendedByte,
    halfSize -> extendedHalf,
    wordSize -> io.mem.rdata
  ))

  switch(io.in.bits.ctrl_signals.lsu.lsu_op) {
    is(LsuSb) {
      size    := byteSize
      isStore := true.B
      wdata   := (io.in.bits.rd2 << byteShift)(31, 0)
      wmask   := (1.U(4.W) << byteOffset)(3, 0)
    }
    is(LsuSh) {
      size    := halfSize
      isStore := true.B
      wdata   := (io.in.bits.rd2 << halfShift)(31, 0)
      wmask   := ("b0011".U(4.W) << Cat(halfOffset, 0.U(1.W)))(3, 0)
    }
    is(LsuSw) {
      size    := wordSize
      isStore := true.B
      wdata   := io.in.bits.rd2
      wmask   := "b1111".U
    }
    is(LsuLbu) {
      size   := byteSize
      isLoad := true.B
    }
    is(LsuLb) {
      size       := byteSize
      isLoad     := true.B
      signExtend := true.B
    }
    is(LsuLhu) {
      size   := halfSize
      isLoad := true.B
    }
    is(LsuLh) {
      size       := halfSize
      isLoad     := true.B
      signExtend := true.B
    }
    is(LsuLw) {
      size   := wordSize
      isLoad := true.B
    }
  }

  val s_req :: s_wait_resp :: Nil = Enum(2)
  val state                       = RegInit(s_req)
  state := MuxLookup(state, s_req)(Seq(
    s_req       -> Mux(io.mem.reqValid && io.mem.reqReady, s_wait_resp, s_req),
    s_wait_resp -> Mux(io.mem.respValid && io.mem.respReady, s_req, s_wait_resp)
  ))

  io.mem.clk       := clock
  io.mem.rst       := reset.asBool
  io.mem.reqValid  := state === s_req && io.in.valid && (isLoad || isStore) && !reset.asBool
  io.mem.respReady := state === s_wait_resp && io.out.ready && !reset.asBool
  io.mem.addr      := io.in.bits.alu_result
  io.mem.wen       := isStore
  io.mem.wdata     := wdata
  io.mem.wmask     := wmask

  io.in.ready  := io.out.ready && Mux(isLoad || isStore,
    state === s_wait_resp && io.mem.respValid,
    state === s_req
  )
  io.out.valid := !reset.asBool && io.in.valid && Mux(isLoad || isStore,
    state === s_wait_resp && io.mem.respValid,
    state === s_req
  )

  io.out.bits.ctrl_signals.wbu := io.in.bits.ctrl_signals.wbu
  io.out.bits.alu_result       := io.in.bits.alu_result
  io.out.bits.mem_rdata        := Mux(isLoad, rdata, 0.U)
  io.out.bits.rd_idx           := io.in.bits.rd_idx
  io.out.bits.pc               := io.in.bits.pc
  io.out.bits.inst             := io.in.bits.inst
  io.out.bits.is_ebreak        := io.in.bits.is_ebreak
}
