#include <klib.h>

int main(const char *args){
  unsigned int cycles, vendor_id, arch_id;
  asm volatile("csrr %0, mvendorid" : "=r"(vendor_id)); // r ask the compilter to assigned a gpr for cycles
  asm volatile("csrr %0, marchid" : "=r"(arch_id));
  printf("ASCII for ysyx: mvendorid = 0x%x\n", vendor_id);
  printf("My ysyx id: marchid = 0x%x\n", arch_id);
  while (1){
    for (int volatile i = 0; i < 100000; i++) ;
    asm volatile("csrr %0, mcycle" : "=r"(cycles)); 
    printf("mcycle = %u\n", cycles);
  }
  return 0;
}