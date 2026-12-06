#include <am.h>

int main(const char *args) {
  volatile uint32_t count = 0;
  for (uint32_t i = 0; i < 32; i ++) {
    count ++;
  }

  if (args[0] == 'a') {
    // Trigger NEMU_ABORT with an unsupported instruction.
    asm volatile("ecall");
  } else {
    // Write outside RAM and registered device regions.
    *(volatile uint32_t *)0x90000000u = count;
  }

  return 1;
}
