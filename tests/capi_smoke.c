#include "lilyco_webview.h"
#include <assert.h>
int main(void) {
 const char *m="id = \"test.app\"\nname = \"Test\"\nentry = \"http://127.0.0.1:4302\"\nwidth = 800\nheight = 600\n";
 assert(lilyco_manifest_validate(m)==1);
 assert(lilyco_manifest_validate(0)==0);
 assert(lilyco_manifest_allows(m,"http://127.0.0.1:4302/test")==1);
 assert(lilyco_manifest_allows(m,"https://example.com")==0);
 return 0;
}
