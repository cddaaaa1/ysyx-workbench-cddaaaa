#ifndef PMEM_H
#define PMEM_H
#include <stdint.h>


#define PMEM_BASE  0x80000000u
#define PMEM_SIZE  0x01000000u  // 16 MiB
#define FLASH_BASE 0x30000000u
#define FLASH_SIZE 0x01000000u  // 16 MiB 
#define MROM_BASE  0x20000000u
#define MROM_SIZE  0x00001000u // 4 KiB

extern uint8_t pmem[PMEM_SIZE];
extern uint8_t flash[FLASH_SIZE];
extern uint8_t mrom[MROM_SIZE];

uint8_t* guest_to_host(uint32_t paddr);

extern "C" int  pmem_load(const char *path);
extern "C" void flash_load(const char *path);
extern "C" int  mrom_load(const char *path);
extern "C" uint32_t pmem_read(uint32_t raddr);
extern "C" void pmem_write(uint32_t waddr, uint32_t wdata, char wmask);
extern "C" void flash_read(int32_t raddr, int32_t *data);
extern "C" void mrom_read(int32_t addr, int32_t *data);
unsigned long long get_time(); 

#endif
