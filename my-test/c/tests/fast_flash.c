#include <am.h>
#include <stdint.h>
#include <stdio.h>

#define FLASH_BASE 0x30000000u
#define FLASH_SIZE 0x01000000u

static int check_word(uint32_t offset, uint32_t expected, unsigned int pass,
                      unsigned int index) {
  uint32_t actual = *(volatile uint32_t *)(FLASH_BASE + offset);
  if (actual == expected) return 0;

  printf("flash read failed: pass=%u index=%u offset=0x%x got=0x%x expected=0x%x\n",
         pass, index, (unsigned)offset, (unsigned)actual, (unsigned)expected);
  return 1;
}

int main(const char *args) {
  (void)args;

  static const uint32_t test_data[] = {
    0x12345678u,
    0xa5a55a5au,
    0x00000000u,
    0xffffffffu,
    0x00000001u,
    0x80000000u,
    0x7fffffffu,
    0xdeadbeefu,
    0x55aa55aau,
    0xaa55aa55u,
    0x01020304u,
    0xf0f1f2f3u,
    0x13579bdfu,
    0x2468ace0u,
    0xfeedfaceu,
    0xc001d00du,
  };
  const unsigned int test_count = sizeof(test_data) / sizeof(test_data[0]);

  for (unsigned int pass = 0; pass < 2; pass++) {
    for (unsigned int i = 0; i < test_count; i++) {
      unsigned int index = pass == 0 ? i : test_count - 1 - i;
      uint32_t offset = index * sizeof(uint32_t);
      if (check_word(offset, test_data[index], pass, index)) return 1;
    }
  }

  if (check_word(FLASH_SIZE - sizeof(uint32_t), 0xdec0ded1u, 2, test_count)) {
    return 1;
  }

  printf("flash read test passed: %u words, 2 orders, boundary checked\n",
         test_count + 1);
  return 0;
}
