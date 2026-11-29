#ifndef LILYCO_WEBVIEW_H
#define LILYCO_WEBVIEW_H
#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif
int32_t lilyco_manifest_validate(const char *manifest);
int32_t lilyco_manifest_allows(const char *manifest, const char *url);
#ifdef __cplusplus
}
#endif
#endif
