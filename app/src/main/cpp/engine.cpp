#include "engine.h"

#include <algorithm>
#include <cmath>

namespace b13 {

Vec2 processStick(float x, float y, float deadzone, float sensitivity) {
    deadzone = std::clamp(deadzone, 0.0f, 0.95f);
    sensitivity = std::clamp(sensitivity, 0.1f, 5.0f);

    float mag = std::sqrt(x * x + y * y);
    if (mag <= deadzone || mag <= 0.0f) {
        return {0.0f, 0.0f};
    }
    mag = std::min(mag, 1.0f);

    float scaled = (mag - deadzone) / (1.0f - deadzone);
    scaled = std::min(1.0f, scaled * sensitivity);

    float len = std::sqrt(x * x + y * y);
    return {x / len * scaled, y / len * scaled};
}

void Engine::init(int screenW, int screenH) {
    std::lock_guard<std::mutex> lock(mu_);
    w_ = static_cast<float>(std::max(screenW, 1));
    h_ = static_cast<float>(std::max(screenH, 1));
    cx_ = w_ / 2.0f;
    cy_ = h_ / 2.0f;
    down_.clear();
}

bool Engine::onKey(int deviceId, int keyCode, bool down) {
    std::lock_guard<std::mutex> lock(mu_);
    const uint64_t key = makeKey(deviceId, keyCode);
    if (down) {
        return down_.insert(key).second;
    }
    return down_.erase(key) > 0;
}

int Engine::onDeviceRemoved(int deviceId) {
    std::lock_guard<std::mutex> lock(mu_);
    const uint32_t id = static_cast<uint32_t>(deviceId);
    int released = 0;
    for (auto it = down_.begin(); it != down_.end();) {
        if (static_cast<uint32_t>(*it >> 32) == id) {
            it = down_.erase(it);
            ++released;
        } else {
            ++it;
        }
    }
    return released;
}

int Engine::keysDown() {
    std::lock_guard<std::mutex> lock(mu_);
    return static_cast<int>(down_.size());
}

Vec2 Engine::mouseMove(float dx, float dy, float sensitivity, float accel) {
    std::lock_guard<std::mutex> lock(mu_);
    const float mag = std::sqrt(dx * dx + dy * dy);
    const float factor = sensitivity * (1.0f + accel * std::min(mag, 50.0f) / 50.0f);
    cx_ = std::clamp(cx_ + dx * factor, 0.0f, w_ - 1.0f);
    cy_ = std::clamp(cy_ + dy * factor, 0.0f, h_ - 1.0f);
    return {cx_, cy_};
}

Vec2 Engine::cursor() {
    std::lock_guard<std::mutex> lock(mu_);
    return {cx_, cy_};
}

Engine& engine() {
    static Engine instance;
    return instance;
}

}  // namespace b13
