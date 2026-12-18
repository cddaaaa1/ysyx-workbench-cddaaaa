#ifdef CONFIG_YSYXSOC
#include "VysyxSoCFull.h"
#include "VysyxSoCFull___024root.h"
using SimTop = VysyxSoCFull;
#define CPU_SIGNAL(name) top__DOT__asic__DOT__cpu__DOT__cpu__DOT__##name
#else
#include "VTOP.h"
#include "VTOP___024root.h"
using SimTop = VTOP;
#define CPU_SIGNAL(name) top__DOT__npc__DOT__##name
#endif
#include "verilated.h"
#include "verilated_vcd_c.h"
#include "include/npc.h"
#include "include/sim.h"
#include "include/reg.h"
#include <cstdio>
#include <cstdlib>

static VerilatedContext *contextp = NULL;
static VerilatedVcdC *tfp = NULL;
static SimTop *top = NULL;

static const auto &gpr_file() {
  return top->rootp->CPU_SIGNAL(gpr__DOT__rf_ext__DOT__Memory);
}

int sim_gpr_count() {
  if (!top) return 0;
  const auto &regs = gpr_file();
  return sizeof(regs) / sizeof(regs[0]);
}

bool sim_read_gpr(int index, uint32_t &value) {
  if (index < 0 || index >= sim_gpr_count()) return false;
  value = (index == 0) ? 0 : gpr_file()[index];
  return true;
}

bool sim_read_pc(uint32_t &value) {
  if (!top) return false;
  value = top->rootp->CPU_SIGNAL(ifu__DOT__pcReg);
  return true;
}

void sim_read_csrs(CPUState &state) {
  const auto &rtl = *top->rootp;
  state.mepc = rtl.CPU_SIGNAL(csr__DOT__mepc);
  state.mcause = rtl.CPU_SIGNAL(csr__DOT__mcause);
  state.mtvec = rtl.CPU_SIGNAL(csr__DOT__mtvec);
  state.mstatus = rtl.CPU_SIGNAL(csr__DOT__mstatus);
}

static void eval_and_dump() {
  top->eval();
  contextp->timeInc(1);
  IFDEF(TRACE_ON, tfp->dump(contextp->time()));
}

bool sim_finished() { return contextp->gotFinish(); }

void single_cycle() {
  top->clock = 1; eval_and_dump();
  top->clock = 0; eval_and_dump();
}

void sim_reset(int cycles) {
  top->reset = 1;
  while (cycles-- > 0) single_cycle();
  top->reset = 0;
  // eval_and_dump();
  npc_state = NPCState{};
}

void sim_init(int argc, char *argv[]) {
  contextp = new VerilatedContext;
  contextp->commandArgs(argc, argv);
  top = new SimTop{contextp};
#ifdef TRACE_ON
  tfp = new VerilatedVcdC;
  contextp->traceEverOn(true);
  top->trace(tfp, 0);
  const char *vcd_path = std::getenv("NPC_VCD");
  if (!vcd_path || !*vcd_path) vcd_path = "dump.vcd";
  tfp->open(vcd_path);
  if (!tfp->isOpen()) {
    std::fprintf(stderr, "Cannot open VCD file: %s\n", vcd_path);
    std::exit(EXIT_FAILURE);
  }
#endif
}

void sim_cleanup() {
  if (!top) return;
  top->final();
  if (tfp) { tfp->close(); delete tfp; tfp = NULL; }
  delete top;
  top = NULL;
  delete contextp;
  contextp = NULL;
}
