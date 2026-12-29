// Regression test for the sound of cores that deliver it one frame at a time (retro_audio_sample_t),
// run against the real LibretroDroid shared library.
// Build once with -DTEST_CORE -shared, and once as the test executable.
//
// 2026-12-29-atari-st-nao-abre-falta-tos-img: callback_audio_sample only wrote a log line and dropped
// the frame, so Hatari (Atari ST), FreeIntv and others had no sound. Nothing here plays the stream:
// the test reads what reached the queue that the audio device consumes.
#ifdef TEST_CORE
#include "libretro.h"
static retro_audio_sample_t sample;
static retro_audio_sample_batch_t batch;
static int singles, batched, tail;
static int16_t counter;
extern "C" void test_core_plan(int s, int b, int t) { singles = s; batched = b; tail = t; }
extern "C" void test_core_restart() { counter = 0; }
static void emit_singles(int n) {
    for (int i = 0; i < n; i++) { counter++; sample(counter, (int16_t) -counter); }
}
void retro_run() {
    emit_singles(singles);
    if (batched > 0) {
        static int16_t data[2048 * 2];
        for (int i = 0; i < batched; i++) { counter++; data[i * 2] = counter; data[i * 2 + 1] = (int16_t) -counter; }
        batch(data, batched);
    }
    emit_singles(tail);
}
void retro_get_system_av_info(retro_system_av_info* info) {
    *info = {};
    info->geometry.base_width = 320;
    info->geometry.base_height = 200;
    info->timing.fps = 50.0;
    info->timing.sample_rate = 44100.0;
}
void retro_set_audio_sample(retro_audio_sample_t cb) { sample = cb; }
void retro_set_audio_sample_batch(retro_audio_sample_batch_t cb) { batch = cb; }
bool retro_load_game(const retro_game_info*) { return true; }
void retro_init() {}
void retro_deinit() {}
void retro_unload_game() {}
void retro_reset() {}
void retro_set_environment(retro_environment_t) {}
void retro_cheat_reset() {}
void retro_cheat_set(unsigned, bool, const char*) {}
unsigned retro_api_version() { return RETRO_API_VERSION; }
void retro_get_system_info(retro_system_info* info) { *info = {}; }
void retro_set_controller_port_device(unsigned, unsigned) {}
size_t retro_serialize_size() { return 0; }
bool retro_serialize(void*, size_t) { return false; }
bool retro_unserialize(const void*, size_t) { return false; }
size_t retro_get_memory_size(unsigned) { return 0; }
void* retro_get_memory_data(unsigned) { return nullptr; }
void retro_set_video_refresh(retro_video_refresh_t) {}
void retro_set_input_poll(retro_input_poll_t) {}
void retro_set_input_state(retro_input_state_t) {}
#else
// Standard headers first: the define below must only open the LibretroDroid classes.
#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <dlfcn.h>
#include <functional>
#include <memory>
#include <mutex>
#include <optional>
#include <sstream>
#include <string>
#include <thread>
#include <unordered_map>
#include <unordered_set>
#include <vector>
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <jni.h>
#include <oboe/Oboe.h>
#include <oboe/FifoBuffer.h>
#define private public
#define protected public
#include "libretrodroid.h"
#undef private
#undef protected

using namespace libretrodroid;

static int failures;
static void (*plan)(int, int, int);
static void (*restart)();

static void check(const char* name, bool ok, const std::string& detail) {
    std::printf("%s %-52s %s\n", ok ? "PASS" : "FAIL", name, detail.c_str());
    if (!ok) failures++;
}

static LibretroDroid& open(const char* core) {
    auto& runtime = LibretroDroid::getInstance();
    runtime.destroy();
    runtime.create(3, core, "/data/local/tmp", "/data/local/tmp", {}, ShaderManager::Config{},
        60.0f, false, false, false, false, std::nullopt, "en");
    static const int8_t rom[1] = {};
    runtime.loadGameFromBytes(rom, sizeof(rom));
    restart();
    return runtime;
}

// The queue counts int16 values, two per frame.
static std::vector<int16_t> drain(LibretroDroid& runtime) {
    std::vector<int16_t> data(runtime.audio->fifoBuffer->getFullFramesAvailable());
    if (!data.empty()) runtime.audio->fifoBuffer->read(data.data(), (int32_t) data.size());
    return data;
}

static bool isRamp(const std::vector<int16_t>& data, int first = 1) {
    for (size_t i = 0; i + 1 < data.size(); i += 2) {
        auto expected = (int16_t) (first + (int) (i / 2));
        if (data[i] != expected || data[i + 1] != (int16_t) -expected) return false;
    }
    return true;
}

// One retro_run: every frame the core delivered is in the queue when step() returns, once and in order.
static void checkStep(const char* core, const char* name, int singles, int batched, int tail) {
    auto& runtime = open(core);
    plan(singles, batched, tail);
    runtime.step();
    auto data = drain(runtime);
    size_t expected = (size_t) (singles + batched + tail);
    check(name, data.size() == expected * 2 && isRamp(data),
        std::to_string(data.size() / 2) + " of " + std::to_string(expected) + " frames");
}

int main(int argc, char** argv) {
    if (argc != 2) return 2;
    void* core = dlopen(argv[1], RTLD_NOW);
    if (!core) { std::printf("%s\n", dlerror()); return 2; }
    plan = reinterpret_cast<void (*)(int, int, int)>(dlsym(core, "test_core_plan"));
    restart = reinterpret_cast<void (*)()>(dlsym(core, "test_core_restart"));
    if (!plan || !restart) return 2;

    if (open(argv[1]).audio->fifoBuffer == nullptr) {
        std::printf("SKIP: this device did not open an output stream\n");
        return 2;
    }

    checkStep(argv[1], "batch only (control)", 0, 882, 0);
    checkStep(argv[1], "one at a time, 50 Hz frame", 882, 0, 0);
    checkStep(argv[1], "one at a time, fewer than the block", 37, 0, 0);
    checkStep(argv[1], "one at a time, exactly two blocks", 1024, 0, 0);
    checkStep(argv[1], "both callbacks in the same frame keep the order", 100, 600, 50);

    { // Fast forward: two retro_run in the same step.
        auto& runtime = open(argv[1]);
        plan(882, 0, 0);
        runtime.setFrameSpeed(2);
        runtime.step();
        auto data = drain(runtime);
        check("fast forward keeps both frames", data.size() == 2 * 882 * 2 && isRamp(data),
            std::to_string(data.size() / 2) + " of 1764 frames");
    }

    { // Muted frames are dropped, not saved for later.
        auto& runtime = open(argv[1]);
        plan(882, 0, 0);
        runtime.setAudioEnabled(false);
        runtime.step();
        size_t muted = drain(runtime).size();
        runtime.setAudioEnabled(true);
        runtime.step();
        auto data = drain(runtime);
        check("mute drops the sound and it comes back", muted == 0 && data.size() == 882 * 2 && isRamp(data, 883),
            std::to_string(muted / 2) + " muted, " + std::to_string(data.size() / 2) + " after");
    }

    { // Frames the core sends before the game has an output (audio == nullptr) must not leak into the next one.
        auto& runtime = LibretroDroid::getInstance();
        runtime.destroy();
        for (int i = 0; i < 100; i++) LibretroDroid::callback_audio_sample(7, 7);
        auto& next = open(argv[1]);
        plan(882, 0, 0);
        next.step();
        auto data = drain(next);
        check("nothing left from the previous session", data.size() == 882 * 2 && isRamp(data),
            std::to_string(data.size() / 2) + " of 882 frames");
    }

    std::fflush(stdout);
    { // Last, because the unpatched library crashes here: the device refused the output stream.
        auto& runtime = open(argv[1]);
        runtime.audio->fifoBuffer = nullptr;
        plan(882, 100, 0);
        runtime.step();
        check("no output stream: the game goes on without sound", true, "");
    }

    LibretroDroid::getInstance().destroy();
    std::printf(failures ? "%d FAILED\n" : "ALL PASSED\n", failures);
    return failures ? 1 : 0;
}
#endif
