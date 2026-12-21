#include "monitor.h"
#include "include/npc.h"
#ifdef ITRACE
#include "include/trace.h"
#endif
#include "sdb/sdb.h"
#ifdef DIFFTEST
#include "include/difftest.h"
#endif
#include <stdio.h>
#include <getopt.h>
#include <cstdlib>

static const char *log_file = NULL;
static const char *img_file = NULL;
static const char *diff_so_file = NULL;
static bool batch = false;
static int difftest_port = 1234;

static int parse_args(int argc, char *argv[]) 
{
  const struct option table[] = {
    {"batch"    , no_argument      , NULL, 'b'},
    {"help"     , no_argument      , NULL, 'h'},
    {"log"      , required_argument, NULL, 'l'},
    {"diff"     , required_argument, NULL, 'd'},
    {"elf"      , required_argument, NULL, 'e'},
    {0          , 0                , NULL,  0 },
  };
  int o;
  while ( (o = getopt_long(argc, argv, "-bhl:d:e:", table, NULL)) != -1) {
    switch (o) {
      case 'b': sdb_set_batch_mode(); break;
      case 'l': log_file     = optarg; break;
      case 'd': diff_so_file = optarg; break;
      // case 'e': elf_file     = optarg; break;
      case 1  : img_file     = optarg; return 0;
      default :
        printf("Usage: %s [OPTION...] IMAGE [args]\n\n", argv[0]);
        printf("\t-b,--batch              run with batch mode\n");
        printf("\t-d,--diff=REF_SO        run DiffTest with reference REF_SO\n");
        printf("\t-l,--log=FILE           output log to FILE\n");
        // printf("\t-e,--elf=FILE           input elf FILE to support MTRACE\n");
        printf("\n");
        exit(0);

    }
  }
  if (img_file == NULL) return -1;

  return 0;
}

bool monitor_is_batch_mode() { return batch; }

bool init_monitor(int argc, char *argv[]) {
  if (parse_args(argc, argv)) return false;

  IFDEF(ITRACE,init_trace(log_file));

  sim_init(argc, argv);
  sim_reset(100);

#ifdef CONFIG_YSYXSOC
  int img_size = mrom_load(img_file);
#else
  int img_size = pmem_load(img_file);

  #endif
  if (img_size < 0) return false;

  // Initialize fixed data for the Flash read test.
  static const uint8_t flash_test_data[] = {
    0x78, 0x56, 0x34, 0x12,
    0x5a, 0x5a, 0xa5, 0xa5,
    0x00, 0x00, 0x00, 0x00,
    0xff, 0xff, 0xff, 0xff,
    0x01, 0x00, 0x00, 0x00,
    0x00, 0x00, 0x00, 0x80,
    0xff, 0xff, 0xff, 0x7f,
    0xef, 0xbe, 0xad, 0xde,
    0xaa, 0x55, 0xaa, 0x55,
    0x55, 0xaa, 0x55, 0xaa,
    0x04, 0x03, 0x02, 0x01,
    0xf3, 0xf2, 0xf1, 0xf0,
    0xdf, 0x9b, 0x57, 0x13,
    0xe0, 0xac, 0x68, 0x24,
    0xce, 0xfa, 0xed, 0xfe,
    0x0d, 0xd0, 0x01, 0xc0,
  };
  memset(flash, 0, sizeof(flash));
  memcpy(flash, flash_test_data, sizeof(flash_test_data));
  flash[FLASH_SIZE - 4] = 0xd1;
  flash[FLASH_SIZE - 3] = 0xde;
  flash[FLASH_SIZE - 2] = 0xc0;
  flash[FLASH_SIZE - 1] = 0xde;

  IFDEF(DIFFTEST,init_difftest(diff_so_file, img_size, difftest_port));

  init_sdb();

  if (batch) sdb_set_batch_mode();
  get_time(); // get start time 
  return true;
}
