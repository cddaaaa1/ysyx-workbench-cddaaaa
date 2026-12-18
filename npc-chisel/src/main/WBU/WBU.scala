 package npc

import chisel3._
import chisel3.util.{Decoupled, MuxLookup, HasBlackBoxPath}
import npc.ControlCodes._

class EBREAK extends BlackBox with HasBlackBoxPath {
  val io = IO (new Bundle {
    val clk       = Input(Clock())
    val is_ebreak = Input(Bool())
    val a0        = Input(UInt(32.W))
  })

  addPath("src/main/WBU/EBREAK.sv")
}

class SimRetire extends BlackBox with HasBlackBoxPath {
  val io = IO(new Bundle {
    val clk    = Input(Clock())
    val commit = Input(Bool())
    val pc     = Input(UInt(32.W))
    val inst   = Input(UInt(32.W))
    val is_skip_ref = Input(Bool())
  })

  addPath("src/main/WBU/SimRetire.sv")
}

class WBU extends Module {
  val io = IO(new Bundle {
    val in  = Flipped(Decoupled(new LsuOut))
    val gpr = Flipped(new gprWriteIO)
    val csr_write = Flipped(new csrWriteIO)
    val csr_trap  = Flipped(new csrTrapIO)
    val a0  = Input(UInt(32.W))
  })

  val pcPlus4 = io.in.bits.pc + 4.U
  val commit  = io.in.fire && !reset.asBool

  io.in.ready  := true.B
  io.gpr.waddr := io.in.bits.rd_idx(3, 0)
  io.gpr.wdata := MuxLookup(io.in.bits.ctrl_signals.wbu.wb_sel, 0.U(32.W))(Seq(
    WbAlu -> io.in.bits.alu_result,
    WbMem -> io.in.bits.mem_rdata,
    WbPc4 -> pcPlus4,
    WbCsr -> io.in.bits.csr_rdata
  ))
  io.gpr.wen   := commit && io.in.bits.ctrl_signals.wbu.gpr_we && !io.in.bits.rd_idx(4)

  io.csr_write.waddr := io.in.bits.csr_addr
  io.csr_write.wdata := io.in.bits.alu_result
  io.csr_write.wen   := commit && io.in.bits.ctrl_signals.wbu.csr_we

  val is_ecall       = io.in.bits.is_ecall
  io.csr_trap.en     := commit && is_ecall
  io.csr_trap.pc     := io.in.bits.pc
  io.csr_trap.code   := Mux(is_ecall, 11.U(32.W), 0.U(32.W))

  val retire = Module(new SimRetire)
  retire.io.clk     := clock
  retire.io.commit  := commit
  retire.io.pc      := io.in.bits.pc
  retire.io.inst    := io.in.bits.inst
  retire.io.is_skip_ref := io.in.bits.is_skip_ref

  val ebreak = Module(new EBREAK)
  ebreak.io.clk       := clock
  ebreak.io.a0        := io.a0
  ebreak.io.is_ebreak := commit && io.in.bits.is_ebreak
}
