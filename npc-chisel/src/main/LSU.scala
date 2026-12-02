package npc

import chisel3._
import chisel3.util._
import npc.ControlCodes._

class LsuOut extends Bundle {
  val ctrl_signals = new Bundle {
    val wbu = new WBUCtrlSignals
  }
  val alu_result = Output(UInt(32.W))
  val mem_rdata = Output(UInt(32.W))
  val rd_idx = Output(UInt(5.W))
  val pc = Output(UInt(32.W))
  val inst = Output(UInt(32.W))
  val is_ebreak = Output(Bool())
}

class LSU extends Module {
  val io = IO(new Bundle {
    val in = Flipped(Decoupled(new ExuOut))
    val out = Decoupled(new LsuOut)
  })

  val byteOffset = io.in.bits.alu_result(1, 0)
  val byteShift = Cat(byteOffset, 0.U(3.W))

  val byteSize = 0.U(2.W)
  val wordSize = 2.U(2.W)
  val size = WireDefault(byteSize)
  val wdata = WireDefault(0.U(32.W))
  val wmask = WireDefault(0.U(4.W))
  val isLoad = WireDefault(false.B)

  val mem = Module(new MEM)
  val readByte = (mem.io.rdata >> byteShift)(7, 0)
  val rdata = Mux(size === wordSize, mem.io.rdata, readByte)

  switch(io.in.bits.ctrl_signals.lsu.lsu_op) {
    is(LsuSb) {
      size := byteSize
      wdata := (io.in.bits.rd2 << byteShift)(31, 0)
      wmask := (1.U(4.W) << byteOffset)(3, 0)
    }
    is(LsuSw) {
      size := wordSize
      wdata := io.in.bits.rd2
      wmask := "b1111".U
    }
    is(LsuLbu) {
      size := byteSize
      isLoad := true.B
    }
    is(LsuLw) {
      size := wordSize
      isLoad := true.B
    }
  }

  val active = io.in.valid && !reset.asBool
  val isStore = wmask.orR
  mem.io.clk := clock
  mem.io.addr := io.in.bits.alu_result
  mem.io.ren := active && isLoad
  mem.io.wen := io.in.fire && !reset.asBool && isStore
  mem.io.wdata := wdata
  mem.io.wmask := wmask

  io.in.ready := io.out.ready
  io.out.valid := io.in.valid
  io.out.bits.ctrl_signals.wbu := io.in.bits.ctrl_signals.wbu
  io.out.bits.alu_result := io.in.bits.alu_result
  io.out.bits.mem_rdata := Mux(isLoad, rdata, 0.U)
  io.out.bits.rd_idx := io.in.bits.rd_idx
  io.out.bits.pc := io.in.bits.pc
  io.out.bits.inst := io.in.bits.inst
  io.out.bits.is_ebreak := io.in.bits.is_ebreak
}
