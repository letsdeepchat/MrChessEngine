/*
 * The coach's voice as a program of its own, run by the app like the Stockfish engine and never linked
 * into it. It contains sherpa-onnx (Apache-2.0), ONNX Runtime (MIT) and espeak-ng (GPL-3.0), so this
 * program is distributed under the GPL-3.0; its source is this file plus scripts/build_coach_voice_android.sh.
 *
 *   coachvoice <voice.onnx> <folder with tokens.txt, espeak-ng-data> <speed, 1 = as trained, less = slower>
 *
 * stdout: "MRV1", int32 sample rate. Then, for every line of text on stdin: chunks of
 * int32 n + n int16 mono samples, ended by int32 0. All little-endian. It ends when stdin closes.
 */
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "sherpa-onnx/c-api/c-api.h"

static int put(const void *p, size_t size, size_t n) { return fwrite(p, size, n, stdout) == n; }

static int32_t on_audio(const float *samples, int32_t n) {
  static int16_t buf[4096];
  while (n > 0) {
    int32_t k = n < 4096 ? n : 4096;
    for (int32_t i = 0; i < k; i++) {
      float v = samples[i];
      if (v > 1) v = 1;
      if (v < -1) v = -1;
      buf[i] = (int16_t)(v * 32767.0f);
    }
    if (!put(&k, 4, 1) || !put(buf, 2, (size_t)k)) return 0; /* the app is gone */
    samples += k;
    n -= k;
  }
  fflush(stdout);
  return 1;
}

int main(int argc, char **argv) {
  if (argc < 4) return 2;
  float speed = strtof(argv[3], NULL);
  if (!(speed >= 0.5f && speed <= 2.0f)) speed = 1.0f;
  static char model[1024], tokens[1024], data[1024];
  snprintf(model, sizeof model, "%s", argv[1]);
  snprintf(tokens, sizeof tokens, "%s/tokens.txt", argv[2]);
  snprintf(data, sizeof data, "%s/espeak-ng-data", argv[2]);

  SherpaOnnxOfflineTtsConfig c;
  memset(&c, 0, sizeof c);
  c.model.vits.model = model;
  c.model.vits.tokens = tokens;
  c.model.vits.data_dir = data;
  c.model.vits.noise_scale = 0.667f;
  c.model.vits.noise_scale_w = 0.8f;
  c.model.vits.length_scale = 1.0f;
  c.model.num_threads = 2;
  c.model.provider = "cpu";
  c.max_num_sentences = 1; /* sound starts after the first sentence */
  const SherpaOnnxOfflineTts *tts = SherpaOnnxCreateOfflineTts(&c);
  if (!tts) return 3;

  int32_t rate = SherpaOnnxOfflineTtsSampleRate(tts), end = 0;
  if (!put("MRV1", 1, 4) || !put(&rate, 4, 1)) return 4;
  fflush(stdout);

  static char line[4096];
  while (fgets(line, sizeof line, stdin)) {
    line[strcspn(line, "\r\n")] = 0;
    if (line[0]) {
      const SherpaOnnxGeneratedAudio *a = SherpaOnnxOfflineTtsGenerateWithCallback(tts, line, 0, speed, on_audio);
      if (a) SherpaOnnxDestroyOfflineTtsGeneratedAudio(a);
    }
    if (!put(&end, 4, 1)) break;
    fflush(stdout);
  }
  SherpaOnnxDestroyOfflineTts(tts);
  return 0;
}
