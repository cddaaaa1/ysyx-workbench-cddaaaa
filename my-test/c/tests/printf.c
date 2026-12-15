#include <klib.h>
#include <limits.h>

int main(const char *args) {
  (void)args;

  putch('A');
  putch('\n');

  int n = printf("hello\n");
  assert(n == sizeof("hello\n") - 1);

  n = printf("number=%d,%d,%d\n", 0, 123, -123);
  assert(n == sizeof("number=0,123,-123\n") - 1);

  n = printf("limits=%d,%d\n", -2147483647 - 1, 2147483647);
  assert(n == sizeof("limits=-2147483648,2147483647\n") - 1);

  int n_unsigned = printf("%u,%u,%u\n", 0u, 123u, 4294967295u);
  assert(n_unsigned == sizeof("0,123,4294967295\n") - 1);

  n = printf("hex=%x,%x,%x,%x\n", 0u, 10u, 255u, 0xffffffffu);
  assert(n == sizeof("hex=0,a,ff,ffffffff\n") - 1);

  n = printf("hex_pad=%04x,%04x,%04x,%04x,%04x,%04x,%04x,%04x\n",
             0u, 1u, 15u, 255u, 4095u, 65535u, 65536u, 0xffffffffu);
  assert(n == sizeof("hex_pad=0000,0001,000f,00ff,0fff,ffff,10000,ffffffff\n") - 1);

  n = printf("string=%s\n", "test");
  assert(n == sizeof("string=test\n") - 1);

  n = printf("empty=%s!\n", "");
  assert(n == sizeof("empty=!\n") - 1);

  n = printf("mixed=%s:%d:%%\n", "ok", -7);
  assert(n == sizeof("mixed=ok:-7:%\n") - 1);

  n = printf("zero=%02d,%02d,%02d\n", 7, 0, 123);
  assert(n == sizeof("zero=07,00,123\n") - 1);

  n = printf("signed=%02d,%02d\n", -7, -123);
  assert(n == sizeof("signed=-7,-123\n") - 1);

  char buf[64];
  n = sprintf(buf, "%ld,%05ld,%4ld,%d", 0L, -7L, 42L, 9);
  assert(strcmp(buf, "0,-0007,  42,9") == 0);
  assert(n == strlen(buf));

  n = sprintf(buf, "%ld,%ld", LONG_MIN, LONG_MAX);
  if (sizeof(long) == 4) {
    assert(strcmp(buf, "-2147483648,2147483647") == 0);
  } else {
    assert(strcmp(buf, "-9223372036854775808,9223372036854775807") == 0);
  }
  assert(n == strlen(buf));

  n = sprintf(buf, "%llu,%012llu,%llu,%u", 0ULL, 4294967296ULL, 18446744073709551615ULL, 42u);
  assert(strcmp(buf, "0,004294967296,18446744073709551615,42") == 0);
  assert(n == strlen(buf));

  n = sprintf(buf, "[%02d][%02d][%s][%%]", 7, -7, "ok");
  assert(strcmp(buf, "[07][-7][ok][%]") == 0);
  assert(n == sizeof("[07][-7][ok][%]") - 1);

  const unsigned int hex_values[] = {
    0u, 1u, 15u, 255u, 4095u, 65535u, 65536u, 0xffffffffu
  };
  const char *hex_expected[] = {
    "0000", "0001", "000f", "00ff", "0fff", "ffff", "10000", "ffffffff"
  };
  for (unsigned int i = 0; i < LENGTH(hex_values); i++) {
    n = sprintf(buf, "%04x", hex_values[i]);
    assert(strcmp(buf, hex_expected[i]) == 0);
    assert(n == strlen(hex_expected[i]));
  }

  n = sprintf(buf, "%02d,%04x,%x,%u,%d,%s,%%",
              7, 10u, 10u, 4294967295u, -7, "ok");
  assert(strcmp(buf, "07,000a,a,4294967295,-7,ok,%") == 0);
  assert(n == sizeof("07,000a,a,4294967295,-7,ok,%") - 1);

  n = printf("width=[%3d], byte=[%02x], signed=[%04d]\n", 7, 10u, -7);
  assert(n == sizeof("width=[  7], byte=[0a], signed=[-007]\n") - 1);

  n = sprintf(buf, "[%3d][%3d][%3d][%3d]", 7, -7, 123, 1234);
  assert(strcmp(buf, "[  7][ -7][123][1234]") == 0);
  assert(n == sizeof("[  7][ -7][123][1234]") - 1);

  n = sprintf(buf, "%02x,%02x,%02x,%02x", 0u, 10u, 255u, 256u);
  assert(strcmp(buf, "00,0a,ff,100") == 0);
  assert(n == sizeof("00,0a,ff,100") - 1);

  n = sprintf(buf, "%04d,%012d,%05u", -7, -2147483647 - 1, 42u);
  assert(strcmp(buf, "-007,-02147483648,00042") == 0);
  assert(n == sizeof("-007,-02147483648,00042") - 1);

  char ch = 'C';
  n = sprintf(buf, "%c%c%c", 'A', 66, ch);
  assert(strcmp(buf, "ABC") == 0);
  assert(n == 3);

  n = sprintf(buf, "[%c]", 0);
  assert(n == 3);
  assert(buf[0] == '[' && buf[1] == '\0' && buf[2] == ']' && buf[3] == '\0');

  printf("printf test passed\n");
  return 0;
}
