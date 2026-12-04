package npc

import chisel3._
import chisel3.util.HasBlackBoxPath

class MemIO extends Bundle {
  val clk       = Input(Clock())
  val rst       = Input(Bool())

  val reqValid  = Input(Bool())
  val reqReady  = Output(Bool())
  val addr      = Input(UInt(32.W))
  val wen       = Input(Bool())
  val wdata     = Input(UInt(32.W))
  val wmask     = Input(UInt(4.W))

  val respValid = Output(Bool())
  val respReady = Input(Bool())
  val rdata     = Output(UInt(32.W))
  val error     = Output(Bool())
}

class MEM extends BlackBox with HasBlackBoxPath {
  val io = IO(new MemIO)
  addPath("src/main/MEM/MEM.sv")
}
