#include "include/npc.h"
#include "monitor/sdb/watchpoint.h"
#ifdef ITRACE
#include "include/trace.h"
#endif
#ifdef DIFFTEST
#include "include/difftest.h"
#endif
#include <stdio.h>
#include <inttypes.h>

#ifndef MAX_CYCLE
#define MAX_CYCLE 2000000000ULL
#endif

#define MAX_INST_TO_PRINT 10

NPCState npc_state;
static bool g_print_step = false;
static uint64_t total_cycles = 0;
static uint64_t total_instructions = 0;

void sim_retire(int pc, int inst, svBit skip_ref) {
  npc_state.retire_pc = uint32_t(pc);
  npc_state.retire_inst = uint32_t(inst);
  npc_state.retired = true;
#ifdef DIFFTEST
  is_skip_ref = skip_ref;
#endif
}

void ebreak(int code) {
  npc_state.halt_ret = uint32_t(code);
  npc_state.state = NPC_END;
}

static bool exec_once() {
  while (npc_state.state == NPC_RUNNING) {
    const bool finished = sim_finished();
    if (finished || total_cycles >= MAX_CYCLE) {
      fprintf(stderr, "NPC stopped before program completion: ");
      if (finished) {
        fprintf(stderr, "simulator finished\n");
      } else {
        fprintf(stderr, "total_cycles=%" PRIu64 " >= MAX_CYCLE=%" PRIu64 "\n",
                total_cycles, static_cast<uint64_t>(MAX_CYCLE));
      }

      npc_state.state = NPC_ABORT;
      npc_state.halt_pc = npc_state.retire_pc;
      return false;
    }
    npc_state.retired = false;
    single_cycle();
    ++total_cycles;
    // Both DPI callbacks have completed after the full cycle.
    if (npc_state.state == NPC_END)
      npc_state.halt_pc = npc_state.retire_pc;
    if (npc_state.retired) return true;
  }
  return false;
}

static void _check_wp() {
  if (check_wp()) {
    /* Use the retired instruction because the current PC may have advanced. */
    printf("At pc = 0x%08" PRIx32 " (inst = 0x%08" PRIx32 ")\n",
           npc_state.retire_pc, npc_state.retire_inst);
    /* Preserve DiffTest failures and program termination. */
    if (npc_state.state == NPC_RUNNING)
      npc_state.state = NPC_STOP;
  }
}

static void execute(uint64_t n) {
  while (n > 0 && npc_state.state == NPC_RUNNING) {
    if (exec_once()) {
      ++total_instructions;
      --n;
#ifdef ITRACE
      itrace(npc_state.retire_pc, npc_state.retire_inst, g_print_step);
#endif
#ifdef DIFFTEST
      uint32_t npc;
      sim_read_pc(npc);
      difftest_step(npc_state.retire_pc, npc);
#endif
      _check_wp();
    }
#ifdef ITRACE
    bool bad_trap = npc_state.state == NPC_END && npc_state.halt_ret != 0;
    if (npc_state.state == NPC_ABORT || bad_trap) iringbuf_dump();
#endif
  }
}

void npc_exec(uint64_t n) {
  g_print_step = (n < MAX_INST_TO_PRINT);
  if (npc_state.state == NPC_END || npc_state.state == NPC_ABORT) {
    puts("Program execution has ended. Restart NPC to run again.");
    return;
  }
  npc_state.state = NPC_RUNNING;
  execute(n);
  if (npc_state.state == NPC_RUNNING) npc_state.state = NPC_STOP;
  else if (npc_state.state == NPC_END)
    printf("NPC: %s at pc = 0x%08x (code = %u)\n",
                npc_state.halt_ret == 0 ? "GOOD TRAP" : "BAD TRAP",
                npc_state.halt_pc, npc_state.halt_ret);
  else if (npc_state.state == NPC_ABORT)
    fprintf(stderr, "NPC: ABORT (last retired pc = 0x%08x)\n",
                 npc_state.retire_pc);
}

void npc_statistics() {
  const double ipc = total_cycles ? double(total_instructions) / total_cycles : 0;
  printf("Simulation: %" PRIu64 " cycles, %" PRIu64
              " instructions, IPC = %.4f, last pc = 0x%08x\n",
              total_cycles, total_instructions, ipc, npc_state.retire_pc);
}
