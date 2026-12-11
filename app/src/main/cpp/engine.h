#pragma once

#include <cstdint>
#include <mutex>
#include <set>

namespace b13 {

struct Vec2 {
    float x;
    float y;
};

// Analógico: zona morta radial + sensibilidade. Entrada em [-1, 1].
Vec2 processStick(float x, float y, float deadzone, float sensitivity);

// Núcleo do motor de entrada (independente de Android/JNI).
class Engine {
public:
    void init(int screenW, int screenH);

    // Retorna true somente quando o estado da tecla mudou.
    // Repetição de "down" (auto-repeat) e "up" sem "down" retornam false.
    bool onKey(int deviceId, int keyCode, bool down);

    // Solta todas as teclas pressionadas do dispositivo. Retorna quantas foram soltas.
    int onDeviceRemoved(int deviceId);

    int keysDown();

    // Movimento relativo do mouse -> posição absoluta do cursor próprio (em px).
    Vec2 mouseMove(float dx, float dy, float sensitivity, float accel);
    Vec2 cursor();

private:
    static uint64_t makeKey(int deviceId, int keyCode) {
        return (static_cast<uint64_t>(static_cast<uint32_t>(deviceId)) << 32) |
               static_cast<uint32_t>(keyCode);
    }

    std::mutex mu_;
    std::set<uint64_t> down_;
    float w_ = 1080.f;
    float h_ = 1920.f;
    float cx_ = 540.f;
    float cy_ = 960.f;
};

Engine& engine();

}  // namespace b13
