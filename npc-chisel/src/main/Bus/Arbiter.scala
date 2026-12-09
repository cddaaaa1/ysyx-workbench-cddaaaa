package npc

import chisel3._
import chisel3.util.{Enum, MuxCase, MuxLookup, is, switch}

class Arbiter extends Module {
  val io = IO(new Bundle {
    val ifu = new AXI4Lite
    val lsu = new AXI4Lite
    val downstream = Flipped(new AXI4Lite)
  })

  val s_idle :: s_ifu_read :: s_lsu_read :: s_lsu_write :: Nil = Enum(4)
  val state = RegInit(s_idle)

  val grant = MuxCase(s_idle, Seq(
    (io.lsu.awvalid || io.lsu.wvalid) -> s_lsu_write,
    io.lsu.arvalid                    -> s_lsu_read,
    io.ifu.arvalid                    -> s_ifu_read
  ))

  state := MuxLookup(state, s_idle)(Seq(
    s_idle      -> grant,
    s_ifu_read  -> Mux(io.ifu.rvalid && io.ifu.rready, s_idle, s_ifu_read),
    s_lsu_read  -> Mux(io.lsu.rvalid && io.lsu.rready, s_idle, s_lsu_read),
    s_lsu_write -> Mux(io.lsu.bvalid && io.lsu.bready, s_idle, s_lsu_write)
  ))

  io.ifu.setSlaveDefaults()
  io.lsu.setSlaveDefaults()
  io.downstream.setMasterDefaults()

  switch(state) {
    is(s_ifu_read)  { AXI4LiteConnect.connectRead(io.ifu, io.downstream) }
    is(s_lsu_read)  { AXI4LiteConnect.connectRead(io.lsu, io.downstream) }
    is(s_lsu_write) { AXI4LiteConnect.connectWrite(io.lsu, io.downstream)}
  }
}
