#include "mapper_core.h"

#include <linux/input.h>

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cmath>
#include <cstdlib>
#include <iterator>
#include <sstream>

#include "engine.h"

namespace b13 {

namespace {

constexpr int kPtrStick = 0;
constexpr int kPtrLook = 1;
constexpr int kPtrCursor = 2;
constexpr int kPtrTap0 = 3;
constexpr size_t kMaxTaps = 24;

int64_t nowUs() {
    return std::chrono::duration_cast<std::chrono::microseconds>(
               std::chrono::steady_clock::now().time_since_epoch()).count();
}

bool isMouseButton(int c) { return c >= BTN_MOUSE && c <= BTN_TASK; }

struct KeyName {
    const char* name;
    int code;
};

#define K(n) {#n, KEY_##n}
const KeyName kKeys[] = {
    K(A), K(B), K(C), K(D), K(E), K(F), K(G), K(H), K(I), K(J), K(K), K(L), K(M),
    K(N), K(O), K(P), K(Q), K(R), K(S), K(T), K(U), K(V), K(W), K(X), K(Y), K(Z),
    {"0", KEY_0}, {"1", KEY_1}, {"2", KEY_2}, {"3", KEY_3}, {"4", KEY_4},
    {"5", KEY_5}, {"6", KEY_6}, {"7", KEY_7}, {"8", KEY_8}, {"9", KEY_9},
    K(F1), K(F2), K(F3), K(F4), K(F5), K(F6), K(F7), K(F8), K(F9), K(F10), K(F11), K(F12),
    K(SPACE), K(ENTER), K(ESC), K(TAB), K(BACKSPACE), K(CAPSLOCK),
    K(MINUS), K(EQUAL), K(COMMA), K(DOT), K(SLASH), K(GRAVE), K(SEMICOLON), K(APOSTROPHE),
    K(UP), K(DOWN), K(LEFT), K(RIGHT),
    {"LSHIFT", KEY_LEFTSHIFT}, {"RSHIFT", KEY_RIGHTSHIFT},
    {"LCTRL", KEY_LEFTCTRL}, {"RCTRL", KEY_RIGHTCTRL},
    {"LALT", KEY_LEFTALT}, {"RALT", KEY_RIGHTALT},
    {"MOUSE_LEFT", BTN_LEFT}, {"MOUSE_RIGHT", BTN_RIGHT}, {"MOUSE_MIDDLE", BTN_MIDDLE},
    {"MOUSE_SIDE", BTN_SIDE}, {"MOUSE_EXTRA", BTN_EXTRA},
    {"PAD_A", BTN_SOUTH}, {"PAD_B", BTN_EAST}, {"PAD_X", BTN_NORTH}, {"PAD_Y", BTN_WEST},
    {"PAD_L1", BTN_TL}, {"PAD_R1", BTN_TR}, {"PAD_L2", BTN_TL2}, {"PAD_R2", BTN_TR2},
    {"PAD_SELECT", BTN_SELECT}, {"PAD_START", BTN_START}, {"PAD_MODE", BTN_MODE},
    {"PAD_THUMBL", BTN_THUMBL}, {"PAD_THUMBR", BTN_THUMBR},
    {"PAD_UP", BTN_DPAD_UP}, {"PAD_DOWN", BTN_DPAD_DOWN},
    {"PAD_LEFT", BTN_DPAD_LEFT}, {"PAD_RIGHT", BTN_DPAD_RIGHT},
};
#undef K

bool lookupKey(const std::string& tok, int& code) {
    std::string u = tok;
    for (auto& c : u) c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
    for (const auto& k : kKeys) {
        if (u == k.name) {
            code = k.code;
            return true;
        }
    }
    char* end = nullptr;
    long v = std::strtol(tok.c_str(), &end, 0);
    if (end != tok.c_str() && *end == '\0' && v > 0 && v < 0x300) {
        code = static_cast<int>(v);
        return true;
    }
    return false;
}

bool parseFloat(const std::string& s, float& out) {
    char* end = nullptr;
    out = std::strtof(s.c_str(), &end);
    return end != s.c_str() && *end == '\0' && std::isfinite(out);
}

}  // namespace

// ───────────────────────── ActionQueue ─────────────────────────

void ActionQueue::push(const TouchAction& a) {
    std::lock_guard<std::mutex> lock(m_);
    if (a.type == kMove) {
        for (auto it = q_.rbegin(); it != q_.rend(); ++it) {
            if (it->pointer == a.pointer) {
                if (it->type == kMove) {
                    it->x = a.x;
                    it->y = a.y;
                    return;
                }
                break;
            }
        }
    }
    q_.push_back(a);
    cv_.notify_one();
}

int ActionQueue::waitPop(TouchAction* out, int max, int timeoutMs) {
    std::unique_lock<std::mutex> lock(m_);
    if (q_.empty() && timeoutMs > 0) {
        cv_.wait_for(lock, std::chrono::milliseconds(timeoutMs), [this] { return !q_.empty(); });
    }
    int n = 0;
    while (n < max && !q_.empty()) {
        out[n++] = q_.front();
        q_.pop_front();
    }
    return n;
}

// ───────────────────────── Perfil ─────────────────────────

bool parseProfile(const std::string& text, Profile& p, std::string& err) {
    p = Profile();
    std::istringstream in(text);
    std::string line;
    int n = 0;
    auto fail = [&](const std::string& m) {
        err = "linha " + std::to_string(n) + ": " + m;
        return false;
    };
    auto unit = [](float v) { return v >= 0.0f && v <= 1.0f; };

    while (std::getline(in, line)) {
        ++n;
        auto hash = line.find('#');
        if (hash != std::string::npos) line.erase(hash);
        std::istringstream ls(line);
        std::vector<std::string> t;
        std::string w;
        while (ls >> w) t.push_back(w);
        if (t.empty()) continue;

        std::string cmd = t[0];
        for (auto& c : cmd) c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));

        if (cmd == "STICK") {
            if (t.size() != 8) return fail("STICK precisa de: cima baixo esquerda direita cx cy raio");
            int* keys[4] = {&p.up, &p.down, &p.left, &p.right};
            for (int i = 0; i < 4; ++i) {
                if (!lookupKey(t[1 + i], *keys[i])) return fail("tecla desconhecida '" + t[1 + i] + "'");
            }
            if (!parseFloat(t[5], p.scx) || !parseFloat(t[6], p.scy) || !parseFloat(t[7], p.sr))
                return fail("números inválidos em STICK");
            if (!unit(p.scx) || !unit(p.scy)) return fail("cx e cy devem estar entre 0 e 1");
            if (p.sr < 0.01f || p.sr > 1.0f) return fail("raio deve estar entre 0.01 e 1");
            p.hasStick = true;
        } else if (cmd == "LOOK") {
            if (t.size() != 5) return fail("LOOK precisa de: cx cy raio sensibilidade");
            if (!parseFloat(t[1], p.lcx) || !parseFloat(t[2], p.lcy) || !parseFloat(t[3], p.lr) ||
                !parseFloat(t[4], p.lsens))
                return fail("números inválidos em LOOK");
            if (!unit(p.lcx) || !unit(p.lcy)) return fail("cx e cy devem estar entre 0 e 1");
            if (p.lr < 0.02f || p.lr > 1.0f) return fail("raio deve estar entre 0.02 e 1");
            if (p.lsens <= 0.0f || p.lsens > 20.0f) return fail("sensibilidade deve estar entre 0 e 20");
            p.hasLook = true;
        } else if (cmd == "FPS") {
            if (t.size() != 4 || !parseFloat(t[1], p.fpsX) || !parseFloat(t[2], p.fpsY) ||
                !parseFloat(t[3], p.fpsAccel))
                return fail("FPS precisa de: sensi_x sensi_y aceleração");
        } else if (cmd == "CURSOR") {
            if (t.size() != 3) return fail("CURSOR precisa de: sensibilidade aceleração");
            if (!parseFloat(t[1], p.cursorSens) || !parseFloat(t[2], p.cursorAccel))
                return fail("números inválidos em CURSOR");
            if (p.cursorSens <= 0.0f || p.cursorSens > 20.0f) return fail("sensibilidade deve estar entre 0 e 20");
            if (p.cursorAccel < 0.0f || p.cursorAccel > 10.0f) return fail("aceleração deve estar entre 0 e 10");
        } else if (cmd == "MOUSE") {
            if (t.size() != 3) return fail("MOUSE precisa de: hz suavizacao");
            float hz = 0;
            if (!parseFloat(t[1], hz) || !parseFloat(t[2], p.smoothing))
                return fail("números inválidos em MOUSE");
            if (hz < 30.0f || hz > 1000.0f) return fail("hz deve estar entre 30 e 1000");
            if (p.smoothing < 0.0f || p.smoothing > 0.95f) return fail("suavizacao deve estar entre 0 e 0.95");
            p.mouseHz = static_cast<int>(hz);
        } else if (cmd == "TOGGLE" || cmd == "PAUSE") {
            if (t.size() != 2) return fail(cmd + " precisa de uma tecla");
            int code = 0;
            if (!lookupKey(t[1], code)) return fail("tecla desconhecida '" + t[1] + "'");
            (cmd == "TOGGLE" ? p.toggleKey : p.pauseKey) = code;
        } else if (cmd == "PAD") {
            if (t.size() != 3) return fail("PAD precisa de: zona_morta velocidade_da_mira");
            if (!parseFloat(t[1], p.padDead) || !parseFloat(t[2], p.padLookSpeed))
                return fail("números inválidos em PAD");
            if (p.padDead < 0.0f || p.padDead > 0.9f) return fail("zona morta deve estar entre 0 e 0.9");
            if (p.padLookSpeed <= 0.0f || p.padLookSpeed > 10000.0f) return fail("velocidade inválida");
        } else if (cmd == "TAP") {
            if (t.size() != 4 && t.size() != 5 && t.size() != 7)
                return fail("TAP precisa de: tecla x y [delay_ms modo duracao_ms]");
            TapBinding b{};
            std::string keyToken = t[1];
            for (auto& c : keyToken) c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
            if (keyToken == "NONE") b.code = 0;
            else if (!lookupKey(t[1], b.code)) return fail("tecla desconhecida '" + t[1] + "'");
            if (!parseFloat(t[2], b.x) || !parseFloat(t[3], b.y)) return fail("números inválidos em TAP");
            if (!unit(b.x) || !unit(b.y)) return fail("x e y devem estar entre 0 e 1");
            if (t.size() == 5) {
                float d = 0;
                if (!parseFloat(t[4], d) || d < 0.0f || d > 1000.0f)
                    return fail("delay_ms deve estar entre 0 e 1000");
                b.delayMs = static_cast<int>(d);
            } else if (t.size() == 7) {
                float delay = 0, duration = 0;
                if (!parseFloat(t[4], delay) || delay < 0.0f || delay > 1000.0f)
                    return fail("delay_ms deve estar entre 0 e 1000");
                b.delayMs = static_cast<int>(delay);
                std::string mode = t[5];
                for (auto& c : mode) c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
                if (mode == "HOLD") b.mode = kHold;
                else if (mode == "TAP") b.mode = kTap;
                else if (mode == "RELEASE") b.mode = kRelease;
                else if (mode == "BOTH") b.mode = kBoth;
                else return fail("modo TAP inválido: use HOLD, TAP, RELEASE ou BOTH");
                if (!parseFloat(t[6], duration) || duration < 20.0f || duration > 1000.0f)
                    return fail("duracao_ms deve estar entre 20 e 1000");
                b.durationMs = static_cast<int>(duration);
            }
            if (p.taps.size() >= kMaxTaps) return fail("máximo de 24 comandos TAP");
            p.taps.push_back(b);
        } else {
            return fail("comando desconhecido '" + t[0] + "'");
        }
    }
    if (p.toggleKey == p.pauseKey) {
        n = 0;
        err = "TOGGLE e PAUSE não podem usar a mesma tecla";
        return false;
    }
    err.clear();
    return true;
}

// ───────────────────────── Núcleo ─────────────────────────

void MapperCore::touchDown(int id, float x, float y) {
    if (isActive(id)) {
        touchMove(id, x, y);
        return;
    }
    pos_[id] = {x, y};
    q_.push({kDown, id, x, y});
}

void MapperCore::touchMove(int id, float x, float y) {
    auto it = pos_.find(id);
    if (it == pos_.end()) return;
    if (it->second.first == x && it->second.second == y) return;
    it->second = {x, y};
    q_.push({kMove, id, x, y});
}

void MapperCore::touchUp(int id) {
    auto it = pos_.find(id);
    if (it == pos_.end()) return;
    q_.push({kUp, id, it->second.first, it->second.second});
    pos_.erase(it);
}

int64_t MapperCore::frameMs() const {
    const int64_t ms = (framePeriodUs() + 999) / 1000;
    return std::clamp<int64_t>(ms, 2, 34);
}

// Período exato em µs (1e6/hz). Truncar para ms (ex.: 1000/120 = 8) dava 125 Hz de
// verdade e criava "batimento" com a tela de 60/120 Hz: quadros com 2 movimentos e
// quadros com 0, que aparecem como engasgo.
int64_t MapperCore::framePeriodUs() const {
    const int64_t hz = std::clamp(prof_.mouseHz, 30, 1000);
    return 1000000 / hz;
}

// Aceleração por velocidade (contagens/ms). 0 = linear. Antes FPS/CURSOR "aceleração"
// eram lidos do perfil mas nunca usados.
float MapperCore::accelGain(float dx, float dy, float accel) const {
    if (accel <= 0.0f) return 1.0f;
    const float ms = static_cast<float>(framePeriodUs()) / 1000.0f;
    const float v = std::sqrt(dx * dx + dy * dy) / std::max(ms, 0.5f);
    return 1.0f + accel * std::min(v / 6.0f, 1.0f);
}

int64_t MapperCore::usUntilNextFrame() {
    std::lock_guard<std::mutex> lock(m_);
    const int64_t d = nextFrameUs_ - nowUs();
    return d > 0 ? d : 0;
}

void MapperCore::firePending(int64_t now) {
    for (auto it = pending_.begin(); it != pending_.end();) {
        if (it->dueMs <= now) {
            if (it->down) touchDown(it->id, it->x, it->y);
            else touchUp(it->id);
            it = pending_.erase(it);
        } else {
            ++it;
        }
    }
}

void MapperCore::releaseAll() {
    std::vector<int> ids;
    for (const auto& kv : pos_) ids.push_back(kv.first);
    for (int id : ids) touchUp(id);
}

void MapperCore::zeroInputs() {
    keys_.clear();
    dirMask_ = 0;
    padLX_ = padLY_ = padRX_ = padRY_ = 0;
    rawLX_ = rawLY_ = rawRX_ = rawRY_ = 0;
    trigL_ = trigR_ = false;
    hatX_ = hatY_ = 0;
    relX_ = relY_ = 0;
    lastSynMs_ = 0;
    nextFrameUs_ = 0;
    pendX_ = pendY_ = 0;
    smoothX_ = smoothY_ = 0;
    pending_.clear();
    padLooking_ = false;
}

void MapperCore::setScreen(int w, int h) {
    std::lock_guard<std::mutex> lock(m_);
    w_ = static_cast<float>(std::max(w, 1));
    h_ = static_cast<float>(std::max(h, 1));
    cx_ = w_ / 2.0f;
    cy_ = h_ / 2.0f;
}

void MapperCore::setProfile(const Profile& p) {
    std::lock_guard<std::mutex> lock(m_);
    releaseAll();
    zeroInputs();
    prof_ = p;
    aim_ = false;
}

void MapperCore::reset() {
    std::lock_guard<std::mutex> lock(m_);
    releaseAll();
    zeroInputs();
    aim_ = false;
    paused_ = false;
    pauseDown_ = false;
}

void MapperCore::togglePause() {
    paused_ = !paused_;
    if (paused_) {
        releaseAll();
        zeroInputs();
    }
}

void MapperCore::toggleAim() {
    if (!prof_.hasLook) return;  // sem visão FPS no keymap, fica no cursor
    pending_.clear();
    touchUp(kPtrCursor);
    touchUp(kPtrLook);
    for (size_t i = 0; i < prof_.taps.size(); ++i) {
        if (isMouseButton(prof_.taps[i].code)) touchUp(kPtrTap0 + static_cast<int>(i));
    }
    for (auto it = keys_.begin(); it != keys_.end();) {
        it = isMouseButton(*it) ? keys_.erase(it) : std::next(it);
    }
    relX_ = relY_ = 0;
    pendX_ = pendY_ = 0;
    aim_ = !aim_;
    // Ao liberar o mouse, a seta volta para o meio da tela, como no PC.
    if (!aim_) {
        cx_ = w_ / 2.0f;
        cy_ = h_ / 2.0f;
    }
}

void MapperCore::updateStick() {
    if (!prof_.hasStick) return;
    float kx = static_cast<float>(((dirMask_ & 8) ? 1 : 0) - ((dirMask_ & 4) ? 1 : 0));
    float ky = static_cast<float>(((dirMask_ & 2) ? 1 : 0) - ((dirMask_ & 1) ? 1 : 0));
    if (kx != 0.0f && ky != 0.0f) {
        kx *= 0.70710678f;
        ky *= 0.70710678f;
    }
    float vx = kx + padLX_;
    float vy = ky + padLY_;
    float mag = std::sqrt(vx * vx + vy * vy);
    if (mag > 1.0f) {
        vx /= mag;
        vy /= mag;
    }
    const float cx = prof_.scx * w_;
    const float cy = prof_.scy * h_;
    const float r = prof_.sr * h_;
    if (vx == 0.0f && vy == 0.0f) {
        touchUp(kPtrStick);
        return;
    }
    if (!isActive(kPtrStick)) touchDown(kPtrStick, cx, cy);
    touchMove(kPtrStick, cx + vx * r, cy + vy * r);
}

void MapperCore::applyLook(float dx, float dy, int64_t now) {
    if (!prof_.hasLook) return;
    // Espera entre soltar/tocar/arrastar, para o jogo enxergar cada etapa em um quadro separado.
    const int64_t kFrameMs = frameMs();
    const float cx0 = prof_.lcx * w_;
    const float cy0 = prof_.lcy * h_;
    const float R = prof_.lr * h_;

    pendX_ += dx;
    pendY_ += dy;
    if (now < waitUntil_) return;

    if (!isActive(kPtrLook)) {
        lookX_ = cx0;
        lookY_ = cy0;
        touchDown(kPtrLook, cx0, cy0);
        waitUntil_ = now + kFrameMs;
        return;
    }

    // Arrasto "infinito": o dedo virtual pode passar dos limites da tela.
    // O limite abaixo é só uma proteção, a dezenas de telas de distância.
    const float minX = cx0 - w_ * 50.0f;
    const float maxX = cx0 + w_ * 50.0f;
    const float minY = cy0 - h_ * 50.0f;
    const float maxY = cy0 + h_ * 50.0f;

    const float nx = lookX_ + pendX_;
    const float ny = lookY_ + pendY_;
    lookX_ = std::clamp(nx, minX, maxX);
    lookY_ = std::clamp(ny, minY, maxY);
    // O que passou da borda fica guardado para depois de recentralizar.
    pendX_ = std::clamp(nx - lookX_, -R, R);
    pendY_ = std::clamp(ny - lookY_, -R, R);
    touchMove(kPtrLook, lookX_, lookY_);

    if (pendX_ != 0.0f || pendY_ != 0.0f) {
        touchUp(kPtrLook);
        waitUntil_ = now + kFrameMs;
    }
}

void MapperCore::keyInternal(int code, bool down, int64_t now) {
    if (now == 0) now = lastTickMs_;
    if (code == prof_.pauseKey) {
        if (down) {
            if (!pauseDown_) {
                pauseDown_ = true;
                togglePause();
            }
        } else {
            pauseDown_ = false;
        }
        return;
    }
    if (capturing_ && down) {  // a próxima tecla vai para o editor, não para o jogo
        captured_ = code;
        capturing_ = false;
        return;
    }
    if (paused_) return;

    if (down) {
        if (!keys_.insert(code).second) return;
    } else {
        if (keys_.erase(code) == 0) return;
    }

    if (code == prof_.toggleKey) {
        if (down) toggleAim();
        return;
    }
    if (prof_.hasStick) {
        int bit = 0;
        if (code == prof_.up) bit = 1;
        else if (code == prof_.down) bit = 2;
        else if (code == prof_.left) bit = 4;
        else if (code == prof_.right) bit = 8;
        if (bit != 0) {
            dirMask_ = down ? (dirMask_ | bit) : (dirMask_ & ~bit);
            updateStick();
            return;
        }
    }
    auto scheduleTap = [&](const TapBinding& binding, int id, int64_t due) {
        // Cliques repetidos no mesmo mapeamento aguardam o toque anterior
        // terminar, para não colapsarem no mesmo dedo virtual.
        for (const auto& pending : pending_) {
            if (pending.id == id && !pending.down) due = std::max(due, pending.dueMs);
        }
        if (isActive(id)) {
            touchUp(id);
            due = std::max(due, now + 1);
        }
        pending_.push_back({id, binding.x * w_, binding.y * h_, due, true});
        pending_.push_back({id, binding.x * w_, binding.y * h_, due + binding.durationMs, false});
    };
    if (isMouseButton(code) && !aim_) {
        if (code == BTN_LEFT) {
            if (down) touchDown(kPtrCursor, cx_, cy_);
            else touchUp(kPtrCursor);
        }
        return;
    }
    for (size_t i = 0; i < prof_.taps.size(); ++i) {
        const TapBinding& b = prof_.taps[i];
        if (b.code != code) continue;
        const int id = kPtrTap0 + static_cast<int>(i);
        if (down) {
            if (b.mode == kHold) {
                if (b.delayMs > 0) pending_.push_back({id, b.x * w_, b.y * h_, now + b.delayMs, true});
                else touchDown(id, b.x * w_, b.y * h_);
            } else if (b.mode == kTap || b.mode == kBoth) {
                scheduleTap(b, id, now + b.delayMs);
            }
        } else {
            if (b.mode == kHold) {
                const bool waiting = std::any_of(pending_.begin(), pending_.end(),
                    [id](const PendingTap& p) { return p.id == id && p.down; });
                if (waiting) {
                    pending_.erase(std::remove_if(pending_.begin(), pending_.end(),
                        [id](const PendingTap& p) { return p.id == id; }), pending_.end());
                } else {
                    touchUp(id);
                }
            } else if (b.mode == kRelease || b.mode == kBoth) {
                scheduleTap(b, id, now + b.delayMs);
            }
        }
    }
}

void MapperCore::onKey(int code, bool down, int64_t now) {
    std::lock_guard<std::mutex> lock(m_);
    keyInternal(code, down, now);
}

void MapperCore::onRel(int axis, int value) {
    std::lock_guard<std::mutex> lock(m_);
    if (paused_) return;
    if (axis == REL_X) relX_ += static_cast<float>(value);
    else if (axis == REL_Y) relY_ += static_cast<float>(value);
}

void MapperCore::onAbs(int axis, int value, int minV, int maxV) {
    std::lock_guard<std::mutex> lock(m_);
    if (paused_ || maxV <= minV) return;
    const float span = static_cast<float>(maxV - minV);
    const float norm01 = static_cast<float>(value - minV) / span;
    const float norm = norm01 * 2.0f - 1.0f;
    switch (axis) {
        case ABS_X:
        case ABS_Y: {
            (axis == ABS_X ? rawLX_ : rawLY_) = norm;
            Vec2 v = processStick(rawLX_, rawLY_, prof_.padDead, 1.0f);
            padLX_ = v.x;
            padLY_ = v.y;
            updateStick();
            break;
        }
        case ABS_RX:
        case ABS_RY: {
            (axis == ABS_RX ? rawRX_ : rawRY_) = norm;
            Vec2 v = processStick(rawRX_, rawRY_, prof_.padDead, 1.0f);
            padRX_ = v.x;
            padRY_ = v.y;
            break;
        }
        case ABS_Z:
        case ABS_RZ: {
            const bool on = norm01 > 0.5f;
            bool& state = (axis == ABS_Z) ? trigL_ : trigR_;
            if (on != state) {
                state = on;
                keyInternal(axis == ABS_Z ? BTN_TL2 : BTN_TR2, on, 0);
            }
            break;
        }
        case ABS_HAT0X: {
            const int nx = value < 0 ? -1 : (value > 0 ? 1 : 0);
            if (nx != hatX_) {
                if (hatX_ < 0) keyInternal(BTN_DPAD_LEFT, false, 0);
                if (hatX_ > 0) keyInternal(BTN_DPAD_RIGHT, false, 0);
                hatX_ = nx;
                if (nx < 0) keyInternal(BTN_DPAD_LEFT, true, 0);
                if (nx > 0) keyInternal(BTN_DPAD_RIGHT, true, 0);
            }
            break;
        }
        case ABS_HAT0Y: {
            const int ny = value < 0 ? -1 : (value > 0 ? 1 : 0);
            if (ny != hatY_) {
                if (hatY_ < 0) keyInternal(BTN_DPAD_UP, false, 0);
                if (hatY_ > 0) keyInternal(BTN_DPAD_DOWN, false, 0);
                hatY_ = ny;
                if (ny < 0) keyInternal(BTN_DPAD_UP, true, 0);
                if (ny > 0) keyInternal(BTN_DPAD_DOWN, true, 0);
            }
            break;
        }
        default:
            break;
    }
}

void MapperCore::onSyn(int64_t now) {
    std::lock_guard<std::mutex> lock(m_);
    if (paused_) {
        relX_ = relY_ = 0;
        lastSynMs_ = now;
        return;
    }
    // Só acumula: quem emite é o relógio fixo em tick(). Emitir aqui (com o
    // timing do USB) deixava os intervalos irregulares.
    lastSynMs_ = now;
}

void MapperCore::applyMouseMotion(int64_t now) {
    float dx = relX_, dy = relY_;
    relX_ = relY_ = 0;
    // Suavização opcional: parte do movimento fica para os próximos quadros,
    // tirando o tremido sem perder distância.
    if (prof_.smoothing > 0.0f) {
        smoothX_ += dx;
        smoothY_ += dy;
        const float k = 1.0f - prof_.smoothing;
        dx = smoothX_ * k;
        dy = smoothY_ * k;
        smoothX_ -= dx;
        smoothY_ -= dy;
    }
    if (std::fabs(dx) < 1e-6f && std::fabs(dy) < 1e-6f) return;

    if (aim_) {
        const float g = accelGain(dx, dy, prof_.fpsAccel);
        applyLook(dx * g * prof_.lsens * prof_.fpsX, dy * g * prof_.lsens * prof_.fpsY, now);
        lastLookMs_ = now;
    } else {
        const float g = accelGain(dx, dy, prof_.cursorAccel);
        cx_ = std::clamp(cx_ + dx * g * prof_.cursorSens, 0.0f, w_ - 1.0f);
        cy_ = std::clamp(cy_ + dy * g * prof_.cursorSens, 0.0f, h_ - 1.0f);
        touchMove(kPtrCursor, cx_, cy_);
    }
}

void MapperCore::tick(int64_t now) {
    std::lock_guard<std::mutex> lock(m_);
    int64_t dt = lastTickMs_ == 0 ? 0 : now - lastTickMs_;
    firePending(now);
    // Relógio fixo: um quadro a cada período exato; mantém a fase (sem deriva)
    // e só ressincroniza depois de ficar parado/atrasado mais de um período.
    {
        const int64_t nu = nowUs();
        if (nu >= nextFrameUs_) {
            const int64_t period = framePeriodUs();
            if (!paused_) applyMouseMotion(now);
            nextFrameUs_ = (nu - nextFrameUs_ > period) ? nu + period : nextFrameUs_ + period;
        }
    }
    // Mouse parado há um tempo e dedo virtual muito longe do ponto da mira:
    // solta para o próximo movimento recomeçar do centro. Limiar bem maior que
    // antes, para não interromper a mira no meio do uso.
    if (aim_ && !padLooking_ && isActive(kPtrLook) && now - lastLookMs_ > 300 &&
        (std::fabs(lookX_ - prof_.lcx * w_) > w_ * 1.5f || std::fabs(lookY_ - prof_.lcy * h_) > h_ * 1.5f)) {
        touchUp(kPtrLook);
        waitUntil_ = now + frameMs();
    }
    lastTickMs_ = now;
    if (dt > 50) dt = 50;
    if (paused_) return;
    const bool padLook = padRX_ != 0.0f || padRY_ != 0.0f;
    if (padLook && dt > 0) {
        const float sp = prof_.padLookSpeed * static_cast<float>(dt) / 1000.0f;
        applyLook(padRX_ * sp, padRY_ * sp, now);
        lastLookMs_ = now;
        padLooking_ = true;
    } else if (aim_ && (pendX_ != 0.0f || pendY_ != 0.0f)) {
        applyLook(0.0f, 0.0f, now);
    }
    if (!padLook && padLooking_ && now - lastLookMs_ > 250) {
        touchUp(kPtrLook);
        padLooking_ = false;
        pendX_ = pendY_ = 0;
    }
}

bool MapperCore::needsFastTick() {
    std::lock_guard<std::mutex> lock(m_);
    return relX_ != 0.0f || relY_ != 0.0f || padRX_ != 0.0f || padRY_ != 0.0f || padLooking_ || pendX_ != 0.0f || pendY_ != 0.0f ||
           !pending_.empty() || std::fabs(smoothX_) > 0.05f || std::fabs(smoothY_) > 0.05f;
}

// op: 0 = consulta, 1 = começa a esperar, 2 = cancela
std::string MapperCore::capture(int op) {
    std::lock_guard<std::mutex> lock(m_);
    if (op == 3 || op == 4) {  // 3 = pausa (fora do jogo), 4 = retoma
        if (op == 3) releaseAll();
        paused_ = op == 3;
        return "";
    }
    if (op != 0) {
        capturing_ = op == 1;
        captured_ = 0;
        return "";
    }
    if (captured_ == 0) return "";
    const int code = captured_;
    captured_ = 0;
    for (const auto& k : kKeys) {
        if (k.code == code) return k.name;
    }
    return std::to_string(code);
}

MapperCore::State MapperCore::state() {
    std::lock_guard<std::mutex> lock(m_);
    return {cx_, cy_, aim_, paused_};
}

int MapperCore::keysDown() {
    std::lock_guard<std::mutex> lock(m_);
    return static_cast<int>(keys_.size());
}

}  // namespace b13
