package npc

import chisel3._
import chisel3.util.HasBlackBoxPath

class MemIO extends Bundle{
  val clk   = Input(Clock())
  val addr  = Input(UInt(32.W))
  val ren   = Input(Bool())
  val wen   = Input(Bool())
  val wdata = Input(UInt(32.W))
  val wmask = Input(UInt(4.W))
  val rdata = Output(UInt(32.W))
}

class MEM extends BlackBox with HasBlackBoxPath {
  val io = IO(new MemIO)
  addPath("src/main/MEM/MEM.sv")
}
