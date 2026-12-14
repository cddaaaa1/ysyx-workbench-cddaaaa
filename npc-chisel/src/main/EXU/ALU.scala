package npc

import chisel3._
import chisel3.util.{is, switch}
import npc.ControlCodes._

class ALU extends Module {
  val io = IO(new Bundle {
    val a          = Input(UInt(32.W))
    val b          = Input(UInt(32.W))
    val alu_op     = Input(UInt(4.W))
    val result     = Output(UInt(32.W))
    val cmp_result = Output(Bool())
  })

  val shamt = io.b(4, 0)

  io.result     := 0.U
  io.cmp_result := false.B

  switch(io.alu_op) {
    is(AluAdd)   { io.result := io.a + io.b }
    is(AluSub)   { io.result := io.a - io.b }
    is(AluAnd)   { io.result := io.a & io.b }
    is(AluOr)    { io.result := io.a | io.b }
    is(AluXor)   { io.result := io.a ^ io.b }
    is(AluSll)   { io.result := (io.a << shamt)(31, 0) }
    is(AluSrl)   { io.result := io.a >> shamt }
    is(AluSra)   { io.result := (io.a.asSInt >> shamt).asUInt }
    is(AluPassA) { io.result := io.a }
    is(AluPassB) { io.result := io.b }

    is(AluSlt) {
      val lt = io.a.asSInt < io.b.asSInt
      io.result     := lt.asUInt
      io.cmp_result := lt
    }

    is(AluSltu) {
      val lt = io.a < io.b
      io.result     := lt.asUInt
      io.cmp_result := lt
    }

    is(AluEq)  { io.cmp_result := io.a === io.b }
    is(AluNe)  { io.cmp_result := io.a =/= io.b }
    is(AluGe)  { io.cmp_result := io.a.asSInt >= io.b.asSInt }
    is(AluGeu) { io.cmp_result := io.a >= io.b }
  }
}
