#ifdef DIFFTEST
#include <dlfcn.h>
#include <assert.h>
#include <stdio.h>
#include "include/pmem.h"
#include "include/difftest.h"
#include "include/reg.h"
#include "include/sim.h"
#include "include/utils.h"

void (*ref_difftest_memcpy)(paddr_t addr, void *buf, size_t n, bool direction) = NULL;
void (*ref_difftest_regcpy)(void *, bool) = NULL;
void (*ref_difftest_exec)(uint64_t n) = NULL;

bool is_skip_ref = false;

static void read_dut_regs() {
  const size_t count = sizeof(cpu_state.gpr) / sizeof(cpu_state.gpr[0]);
  for (size_t i = 0; i < count; i++) {
    sim_read_gpr(i, cpu_state.gpr[i]);
  }
  sim_read_csrs(cpu_state);
}

void init_difftest(const char *ref_so_file, long img_size, int port) {
  assert(ref_so_file != NULL);

  void *handle;
  handle = dlopen(ref_so_file, RTLD_LAZY);
  assert(handle);

  ref_difftest_memcpy = (void (*)(paddr_t, void *, size_t, bool))dlsym(handle, "difftest_memcpy");
  assert(ref_difftest_memcpy);

  ref_difftest_exec = (void (*)(uint64_t))dlsym(handle, "difftest_exec");
  assert(ref_difftest_exec);

  ref_difftest_regcpy = (void (*)(void *dut, bool direction))dlsym(handle, "difftest_regcpy");
  assert(ref_difftest_regcpy);

  void (*ref_difftest_init)(int) = (void (*)(int))dlsym(handle, "difftest_init");
  assert(ref_difftest_init);

  printf("[difftest] REF: %s\n", ref_so_file);

  ref_difftest_init(port);
  #ifdef CONFIG_YSYXSOC
    ref_difftest_memcpy(MROM_BASE, mrom, img_size, DIFFTEST_TO_REF);
  #else
    ref_difftest_memcpy(PMEM_BASE, pmem, img_size, DIFFTEST_TO_REF);
  #endif

  read_dut_regs();
  sim_read_pc(cpu_state.pc);
  ref_difftest_regcpy(&cpu_state, DIFFTEST_TO_REF);
}

static bool check_csr(const char *name, uint32_t ref, uint32_t dut, vaddr_t pc) {
  if (ref == dut) return true;
  printf(ANSI_FMT("[difftest] %s is different at pc = 0x%08x, ref = 0x%08x, dut = 0x%08x", ANSI_FG_YELLOW) "\n",
         name, pc, ref, dut);
  return false;
}

static bool difftest_checkregs(CPUState *ref_r, vaddr_t pc) {
  if (ref_r->pc != cpu_state.pc) {
    printf(ANSI_FMT("[difftest] pc is different at pc = 0x%08x, ref.pc = 0x%08x, dut.pc = 0x%08x", ANSI_FG_YELLOW) "\n",
       pc, ref_r->pc, cpu_state.pc);
    return false;
  }
  size_t gpr_count = sizeof(cpu_state.gpr) / sizeof(cpu_state.gpr[0]);
  for (size_t i = 0; i < gpr_count; i++) {
    if (ref_r->gpr[i] != cpu_state.gpr[i]) {
      printf(ANSI_FMT("[difftest] gpr[%zu] is different at pc = 0x%08x, ref.gpr[%zu] = 0x%08x, dut.gpr[%zu] = 0x%08x", ANSI_FG_YELLOW) "\n",
       i, pc, i, ref_r->gpr[i], i, cpu_state.gpr[i]);
      return false;
    }
  }
  return check_csr("mepc", ref_r->mepc, cpu_state.mepc, pc) &&
         check_csr("mtvec", ref_r->mtvec, cpu_state.mtvec, pc) &&
         check_csr("mcause", ref_r->mcause, cpu_state.mcause, pc) &&
         check_csr("mstatus", ref_r->mstatus, cpu_state.mstatus, pc);
}

static void checkregs(CPUState *ref, vaddr_t pc) {
  if (!difftest_checkregs(ref, pc)) {
    npc_state.state = NPC_ABORT;
    npc_state.halt_pc = pc;
    reg_display();
  }
}

void difftest_step(vaddr_t pc, vaddr_t npc) {
  CPUState ref_r;
  //TODO: skip_dut_nr_instr

  read_dut_regs();
  cpu_state.pc = npc;

  if (is_skip_ref) {
    ref_difftest_regcpy(&cpu_state, DIFFTEST_TO_REF);
    is_skip_ref = false;
    return;
  }

  ref_difftest_exec(1);
  ref_difftest_regcpy(&ref_r, DIFFTEST_TO_DUT);
  checkregs(&ref_r, pc);
}
#endif
