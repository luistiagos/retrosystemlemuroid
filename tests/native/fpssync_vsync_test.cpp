// Regression test for docs/bugs/open/2026-10-23-pokemon-ds-roda-acelerado-com-acelerar-desligado-moto-g86.md
//
// Drives libretrodroid::FPSSync the way LibretroDroid::step() does, with a simulated vsync, and
// measures how many emulated frames per second it asks for. The game is created on a 60 Hz panel
// (vsync mode); the panel then refreshes at 60, 90 or 120 Hz. Emulation must stay at the content
// rate in all of them.
//
// Also covers 2026-12-29-dos-congela-quando-o-jogo-troca-o-modo-de-video: when the core changes its
// AV timing, step() replaces the FPSSync between advanceFrames() and wait(). That wait() must return
// and the game must keep running at the new rate.

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <future>
#include <memory>
#include <thread>

#include "fpssync.h"

using Clock = std::chrono::steady_clock;

static const double CONTENT_FPS = 59.8261; // melonDS / DeSmuME
static const double SCREEN_FPS_AT_CREATE = 60.0;

struct Result {
    double emulatedFps;
    double timeStretchFactor;
};

// stallEvery > 0 inserts a 100 ms stall every stallEvery vsyncs, followed by 3 back-to-back calls:
// what BufferQueue does after a slow frame. That must not be mistaken for a faster panel.
static Result run(libretrodroid::FPSSync& sync, double panelHz, double seconds, int stallEvery = 0) {
    auto period = std::chrono::duration_cast<Clock::duration>(std::chrono::duration<double>(1.0 / panelHz));

    auto begin = Clock::now();
    auto measureFrom = begin + std::chrono::seconds(1);
    auto end = begin + std::chrono::duration_cast<Clock::duration>(std::chrono::duration<double>(seconds));
    auto nextVSync = begin;

    unsigned long frames = 0;
    unsigned long calls = 0;
    int burst = 0;
    Clock::time_point measuredStart{};
    while (Clock::now() < end) {
        unsigned requested = std::min(sync.advanceFrames(), 2u); // LibretroDroid::step()
        sync.wait();

        auto now = Clock::now();
        if (now >= measureFrom) {
            if (measuredStart == Clock::time_point{}) measuredStart = now;
            frames += requested;
        }

        calls++;
        if (burst > 0) {
            burst--;
            continue;
        }
        if (stallEvery > 0 && calls % stallEvery == 0) {
            std::this_thread::sleep_for(std::chrono::milliseconds(100));
            burst = 3;
            nextVSync = Clock::now();
            continue;
        }

        // eglSwapBuffers: blocks until the next vsync tick.
        do { nextVSync += period; } while (nextVSync <= Clock::now());
        std::this_thread::sleep_until(nextVSync);
    }

    double measuredSeconds = std::chrono::duration<double>(Clock::now() - measuredStart).count();
    return { frames / measuredSeconds, sync.getTimeStretchFactor() };
}

static Result simulate(double panelHz, double seconds, int stallEvery = 0) {
    libretrodroid::FPSSync sync(CONTENT_FPS, SCREEN_FPS_AT_CREATE);
    return run(sync, panelHz, seconds, stallEvery);
}

static int failures = 0;

static void check(const char* name, bool ok, const Result& r) {
    std::printf("%s %-40s emulated %.2f fps, time stretch %.4f\n", ok ? "PASS" : "FAIL", name, r.emulatedFps, r.timeStretchFactor);
    if (!ok) failures++;
}

static bool nearContent(double fps, double tolerance) {
    return std::abs(fps - CONTENT_FPS) / CONTENT_FPS <= tolerance;
}

// The step() in which the core changes its AV timing, then two seconds of game at the new rate.
static void checkTimingChange(const char* name, double fromFps, double toFps, double panelHz) {
    auto sync = std::make_shared<libretrodroid::FPSSync>(fromFps, panelHz);
    for (int i = 0; i < 10; i++) {
        sync->advanceFrames();
        sync->wait();
    }

    sync->advanceFrames();
    sync = std::make_shared<libretrodroid::FPSSync>(toFps, panelHz); // updateSystemAVTiming()
    sync->reset();

    // In its own thread: without the fix this wait() sleeps for 292 years.
    auto done = std::make_shared<std::promise<void>>();
    auto returned = done->get_future();
    std::thread([sync, done] { sync->wait(); done->set_value(); }).detach();
    if (returned.wait_for(std::chrono::seconds(1)) != std::future_status::ready) {
        std::printf("FAIL %-40s wait() did not return\n", name);
        failures++;
        return;
    }

    Result r = run(*sync, panelHz, 3.0);
    check(name, std::abs(r.emulatedFps - toFps) / toFps <= 0.03, r);
}

int main() {
    const double vsyncStretch = CONTENT_FPS / SCREEN_FPS_AT_CREATE;

    // 60 Hz panel: keeps vsync pacing (one frame per vsync, audio stretched).
    Result r60 = simulate(60.0, 4.0);
    check("60 Hz panel keeps vsync", nearContent(r60.emulatedFps, 0.03) && r60.timeStretchFactor == vsyncStretch, r60);

    Result rStall = simulate(60.0, 4.0, 30);
    check("60 Hz panel with stalls keeps vsync", rStall.timeStretchFactor == vsyncStretch, rStall);

    // Panel rate raised after the game started (MTK touch boost / adaptive refresh).
    Result r90 = simulate(90.0, 4.0);
    check("90 Hz panel runs at content rate", nearContent(r90.emulatedFps, 0.03), r90);

    Result r120 = simulate(120.0, 4.0);
    check("120 Hz panel runs at content rate", nearContent(r120.emulatedFps, 0.03), r120);

    // DOS changing video mode (values logged by DOSBox Pure), always paced by the clock.
    checkTimingChange("DOS mode change on 60 Hz panel", 70.086594, 70.086304, 60.0);
    checkTimingChange("DOS mode change on 90 Hz panel", 70.086594, 70.086304, 90.0);
    checkTimingChange("DOS mode change on 120 Hz panel", 70.086594, 70.086304, 120.0);

    // PAL/NTSC switch: leaves the vsync mode, and the way back.
    checkTimingChange("NTSC to PAL on 60 Hz panel", 59.94, 50.0, 60.0);
    checkTimingChange("PAL to NTSC on 60 Hz panel", 50.0, 59.94, 60.0);

    std::printf("%s\n", failures == 0 ? "ALL PASSED" : "FAILED");
    return failures == 0 ? 0 : 1;
}
