#include <klib.h>
#include <stdint.h>

static uint64_t read_cycles(void) {
  uint32_t high, low, high_after;
  do {
    asm volatile("csrr %0, mcycleh" : "=r"(high));
    asm volatile("csrr %0, mcycle" : "=r"(low));
    asm volatile("csrr %0, mcycleh" : "=r"(high_after));
  } while (high != high_after);
  return ((uint64_t)high << 32) | low;
}

int main(const char *args){
  //csrrs
  unsigned int vendor_id, arch_id;
  asm volatile("csrr %0, mvendorid" : "=r"(vendor_id));
  asm volatile("csrr %0, marchid" : "=r"(arch_id));
  printf("ASCII for ysyx: mvendorid = 0x%x\n", vendor_id);
  printf("My ysyx id: marchid = 0x%x\n", arch_id);

  //csrrw 
  asm volatile("li t1, 0x80000060");
  asm volatile("csrw mepc, t1");
  unsigned int epc; 
  asm volatile("csrr %0, mepc" : "=r"(epc));
  printf("mepc = 0x%x\n",epc);

  while (1){
    for (int volatile i = 0; i < 100000; i++) ;
    uint64_t cycles = read_cycles();
    printf("mcycle = 0x%08x%08x (%llu)\n", (unsigned int)(cycles >> 32),
           (unsigned int)cycles, (unsigned long long)cycles);
  }
  return 0;
}
