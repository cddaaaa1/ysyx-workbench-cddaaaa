#ifndef NPC_H
#define NPC_H

#include <svdpi.h>
#include "utils.h"
#include "macro.h"
#include "pmem.h"

#include "sim.h"

extern "C" void sim_retire(int pc, int inst, svBit skip_ref);
extern "C" void ebreak(int code);
void npc_exec(uint64_t n);
void npc_statistics();
#endif
