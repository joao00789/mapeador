#pragma once

#include <condition_variable>
#include <cstdint>
#include <deque>
#include <map>
#include <mutex>
#include <set>
#include <string>
#include <utility>
#include <vector>

namespace b13 {

enum ActionType { kDown = 0, kMove = 1, kUp = 2 };

struct TouchAction {
    int type;     // ActionType
    int pointer;  // id do dedo (0..31)
    float x;      // pixels
    float y;
};

// Fila produtor/consumidor. Movimentos do mesmo dedo ainda não consumidos são
// fundidos (evita inundar o injetor com mouse de 1000 Hz).
class ActionQueue {
public:
    void push(const TouchAction& a);
    int waitPop(TouchAction* out, int max, int timeoutMs);

private:
    std::mutex m_;
    std::condition_variable cv_;
    std::deque<TouchAction> q_;
};

enum TapMode { kHold = 0, kTap = 1, kRelease = 2, kBoth = 3 };

struct TapBinding {
    int code;
    float x;  // 0..1
    float y;  // 0..1
    int delayMs = 0;  // atraso antes do toque ao pressionar
    TapMode mode = kHold;
    int durationMs = 90;
};

struct Profile {
    bool hasStick = false;
    int up = 0, down = 0, left = 0, right = 0;
    float scx = 0.15f, scy = 0.7f, sr = 0.12f;  // centro e raio (raio relativo à altura)

    bool hasLook = false;
    float lcx = 0.65f, lcy = 0.5f, lr = 0.2f, lsens = 1.0f;

    float fpsX = 1.0f, fpsY = 1.0f, fpsAccel = 0.0f;
    float cursorSens = 1.0f, cursorAccel = 0.0f;
    int mouseHz = 120;        // taxa de atualização do mouse/mira
    float smoothing = 0.0f;   // suavização do movimento (0 = desligada)
    int toggleKey = 59;  // KEY_F1
    int pauseKey = 88;   // KEY_F12
    float padDead = 0.15f, padLookSpeed = 900.0f;

    std::vector<TapBinding> taps;
};

// Interpreta o texto do perfil. Em caso de erro devolve false e "linha N: ...".
bool parseProfile(const std::string& text, Profile& out, std::string& err);

class MapperCore {
public:
    struct State {
        float cx;
        float cy;
        bool aim;
        bool paused;
    };

    explicit MapperCore(ActionQueue& q) : q_(q) {}

    void setScreen(int w, int h);
    void setProfile(const Profile& p);
    void reset();

    void onKey(int code, bool down, int64_t nowMs);
    void onRel(int axis, int value);
    void onAbs(int axis, int value, int minV, int maxV);
    void onSyn(int64_t nowMs);
    void tick(int64_t nowMs);

    bool needsFastTick();
    // Microssegundos até o próximo quadro do mouse (0 se já passou).
    int64_t usUntilNextFrame();
    State state();
    int keysDown();
    std::string capture(int op);

private:
    // Todas as funções abaixo assumem m_ travado.
    bool isActive(int id) const { return pos_.count(id) != 0; }
    void touchDown(int id, float x, float y);
    void touchMove(int id, float x, float y);
    void touchUp(int id);
    void releaseAll();
    void zeroInputs();
    void keyInternal(int code, bool down, int64_t now);
    int64_t frameMs() const;
    int64_t framePeriodUs() const;
    float accelGain(float dx, float dy, float accel) const;
    void firePending(int64_t now);
    void applyMouseMotion(int64_t now);
    void updateStick();
    void applyLook(float dx, float dy, int64_t now);
    float pendX_ = 0, pendY_ = 0;
    int64_t waitUntil_ = 0;
    bool padLooking_ = false;
    void toggleAim();
    void togglePause();

    ActionQueue& q_;
    std::mutex m_;
    Profile prof_;
    float w_ = 1920.f, h_ = 1080.f;
    float cx_ = 960.f, cy_ = 540.f;
    bool aim_ = false;
    bool paused_ = false;
    bool capturing_ = false;
    int captured_ = 0;
    bool pauseDown_ = false;

    std::set<int> keys_;
    std::map<int, std::pair<float, float>> pos_;  // dedos ativos -> última posição

    int dirMask_ = 0;  // 1=cima 2=baixo 4=esq 8=dir
    float padLX_ = 0, padLY_ = 0, padRX_ = 0, padRY_ = 0;
    float rawLX_ = 0, rawLY_ = 0, rawRX_ = 0, rawRY_ = 0;
    bool trigL_ = false, trigR_ = false;
    int hatX_ = 0, hatY_ = 0;

    float relX_ = 0, relY_ = 0;
    float lookX_ = 0, lookY_ = 0;
    int64_t lastLookMs_ = 0;
    int64_t nextFrameUs_ = 0;  // relógio fixo do mouse (µs), sem deriva
    int64_t lastTickMs_ = 0;
    int64_t lastSynMs_ = 0;
    float smoothX_ = 0, smoothY_ = 0;  // resíduo da suavização

    struct PendingTap {
        int id;
        float x, y;
        int64_t dueMs;
        bool down;
    };
    std::vector<PendingTap> pending_;
};

}  // namespace b13
