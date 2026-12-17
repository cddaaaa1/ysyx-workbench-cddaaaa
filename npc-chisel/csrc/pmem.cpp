#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <assert.h>
#include "include/pmem.h"
#include "include/macro.h"
#include <sys/time.h>
         

static uint8_t g_uart_lc = 0; 

uint8_t pmem[PMEM_SIZE];
uint8_t flash[FLASH_SIZE];
uint8_t mrom[MROM_SIZE];

uint8_t* guest_to_host(uint32_t paddr) {
  return pmem + (paddr - PMEM_BASE);
}

int pmem_load(const char *path)
{
  FILE *fp = fopen(path, "rb");
  if (fp == NULL) {
    perror(path);
    return -1;
  }
  memset(pmem, 0, sizeof(pmem));
  size_t size = fread(pmem, 1, sizeof(pmem), fp);
  fclose(fp);

  if (size == 0) {
    fprintf(stderr, "%s: no instruction loaded\n", path);
    return -1;
  }
  printf("[pmem-RTL] %s: %u bytes loaded at 0x%08x\n", path, (unsigned)size, PMEM_BASE);
  return (int)size;
}

void flash_load(const char *path)
{
  FILE *fp = fopen(path, "rb");
  assert(fp != NULL);

  memset(flash, 0, sizeof(flash));
  size_t size = fread(flash, 1, sizeof(flash), fp);
  fclose(fp);

  assert(size > 0);
  printf("[flash-RTL] %s: %u bytes loaded at 0x%08x\n", path, (unsigned)size, FLASH_BASE);
}

void mrom_load(const char *path)
{
  FILE *fp = fopen(path, "rb");
  assert(fp != NULL);

  memset(mrom, 0, sizeof(mrom));
  size_t size = fread(mrom, 1, sizeof(mrom), fp);
  fclose(fp);

  assert(size > 0);
  printf("[mrom-RTL] %s: %u bytes loaded at 0x%08x\n", path, (unsigned)size, FLASH_BASE);
}

void mrom_read(int32_t raddr, int32_t *data) {
  uint32_t off = (uint32_t)raddr & 0xFFFFFFu;
  off &= ~0x3u;

  if (off + 4 > MROM_SIZE) {
    fprintf(stderr, "[mrom-RTL] read out of range: off = 0x%08x\n", off);
    *data = 0;
    return;
  }

  uint32_t temp = (uint32_t)mrom[off + 0]
    | (uint32_t)mrom[off + 1] << 8
    | (uint32_t)mrom[off + 2] << 16
    | (uint32_t)mrom[off + 3] << 24;

  *data = (int32_t)temp;
}

static int addr_valid(uint32_t addr)
{
  if (addr - PMEM_BASE >= PMEM_SIZE){
    fprintf(stderr, "[pmem-RTL] access out of range: 0x%08x (base = 0x%08x, size = 0x%x)\n",
      addr, PMEM_BASE, PMEM_SIZE);
    return 0;
  }
  return 1;
}

unsigned long long get_time() {
  struct timeval now;
  if (gettimeofday(&now, NULL) != 0) {
    perror("gettimeofday");
    abort();
  }

  unsigned long long current_us =
      (unsigned long long)now.tv_sec * 1000000ULL
      + (unsigned long long)now.tv_usec;

  static const unsigned long long start_us = current_us;
  return current_us - start_us;
}

uint32_t pmem_read(uint32_t raddr)
{	
  // mtime in CLINT.sv doest the job now 
  // if (raddr == 0x20000000) { return get_time() & 0xffffffff;}
  // else if (raddr == 0x20000004) { return get_time() >> 32; }

  uint32_t addr = raddr & ~0x3u;
  if (!addr_valid(raddr))
    return 0;

  uint32_t off = addr - PMEM_BASE;
  uint32_t rdata	=((uint32_t)pmem[off + 0]
    | (uint32_t)pmem[off + 1] << 8
    | (uint32_t)pmem[off + 2] << 16
    | (uint32_t)pmem[off + 3] << 24);
  IFDEF(MTRACE, printf("[mtrace-RTL] R addr = 0x%08x  rdata = 0x%08x\n",raddr,rdata));
  return rdata;
}

void pmem_write(uint32_t waddr, uint32_t wdata, char wmask)
{ 
  // UART.sv does the job now
  // if (waddr == SERIAL_PORT) {
  //   fputc(wdata & 0xff,stderr);
  //   return;
  // }

  uint32_t addr = waddr & ~0x3u;
  if (!addr_valid(waddr))
    return;
  uint32_t off = addr - PMEM_BASE;

  if (wmask & 0x1) pmem[off]     = (wdata & 0xff);
  if (wmask & 0x2) pmem[off + 1] = (wdata >> 8) & 0xff;
  if (wmask & 0x4) pmem[off + 2] = (wdata >> 16) & 0xff;
  if (wmask & 0x8) pmem[off + 3] = (wdata >> 24) & 0xff;

  IFDEF(MTRACE, printf("[mtrace-RTL] W addr = 0x%08x  wdata = 0x%08x\n",waddr,wdata));
}

void flash_read(int32_t raddr, int32_t *data)
{
  uint32_t off = (uint32_t)raddr & 0xFFFFFFu;
  off &= ~0x3u;

  if (off + 4 > FLASH_SIZE) {
    fprintf(stderr, "[flash-RTL] read out of range: off = 0x%08x\n", off);
    *data = 0;
    return;
  }

  uint32_t temp = (uint32_t)flash[off + 0]
    | (uint32_t)flash[off + 1] << 8
    | (uint32_t)flash[off + 2] << 16
    | (uint32_t)flash[off + 3] << 24;

  *data = (int32_t)temp;
}
