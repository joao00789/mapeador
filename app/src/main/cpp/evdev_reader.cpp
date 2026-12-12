#include "evdev_reader.h"

#include <dirent.h>
#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <sys/ioctl.h>
#include <sys/resource.h>
#include <unistd.h>

#include <algorithm>
#include <cerrno>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <sstream>

namespace b13 {

namespace {

constexpr int kBits = static_cast<int>(sizeof(unsigned long) * 8);

inline bool testBit(const unsigned long* a, int bit) { return (a[bit / kBits] >> (bit % kBits)) & 1UL; }

int64_t nowMs() {
    using namespace std::chrono;
    return duration_cast<milliseconds>(steady_clock::now().time_since_epoch()).count();
}

const char* busLabel(int bus) {
    switch (bus) {
        case BUS_USB: return "USB";
        case BUS_BLUETOOTH: return "Bluetooth";
        case BUS_VIRTUAL: return "Virtual";
        case BUS_HOST:
        case BUS_I8042:
        case BUS_I2C:
        case BUS_SPI:
        case BUS_PCI:
        case BUS_ISA: return "Interno";
        default: return "Outro";
    }
}

std::string ascii(const std::string& s) {
    std::string out;
    for (unsigned char c : s) out += (c >= 0x20 && c < 0x7f && c != '\t') ? static_cast<char>(c) : '?';
    return out;
}

bool probe(int fd, DeviceInfo& d) {
    char name[256] = {0};
    if (ioctl(fd, EVIOCGNAME(sizeof(name) - 1), name) < 0) std::strcpy(name, "?");
    d.name = name;
    input_id id{};
    if (ioctl(fd, EVIOCGID, &id) == 0) {
        d.bus = id.bustype;
        d.vendor = id.vendor;
        d.product = id.product;
    }
    unsigned long ev[EV_MAX / kBits + 1] = {0};
    unsigned long key[KEY_MAX / kBits + 1] = {0};
    unsigned long rel[REL_MAX / kBits + 1] = {0};
    unsigned long abs_[ABS_MAX / kBits + 1] = {0};
    if (ioctl(fd, EVIOCGBIT(0, sizeof(ev)), ev) < 0) return false;
    if (testBit(ev, EV_KEY)) ioctl(fd, EVIOCGBIT(EV_KEY, sizeof(key)), key);
    if (testBit(ev, EV_REL)) ioctl(fd, EVIOCGBIT(EV_REL, sizeof(rel)), rel);
    if (testBit(ev, EV_ABS)) ioctl(fd, EVIOCGBIT(EV_ABS, sizeof(abs_)), abs_);

    const bool hasKey = testBit(ev, EV_KEY);
    d.kbd = hasKey && testBit(key, KEY_A) && testBit(key, KEY_SPACE) && testBit(key, KEY_ENTER);
    d.mouse = hasKey && testBit(ev, EV_REL) && testBit(rel, REL_X) && testBit(rel, REL_Y) &&
              testBit(key, BTN_LEFT);
    const bool touch = testBit(abs_, ABS_MT_POSITION_X) || (hasKey && testBit(key, BTN_TOUCH));
    d.pad = hasKey && testBit(ev, EV_ABS) && testBit(abs_, ABS_X) && testBit(abs_, ABS_Y) && !touch &&
            (testBit(key, BTN_SOUTH) || testBit(key, BTN_TRIGGER));
    return true;
}

bool listEventPaths(std::vector<std::string>& out) {
    DIR* dir = opendir("/dev/input");
    if (!dir) return false;
    while (dirent* e = readdir(dir)) {
        if (std::strncmp(e->d_name, "event", 5) == 0) out.push_back(std::string("/dev/input/") + e->d_name);
    }
    closedir(dir);
    std::sort(out.begin(), out.end());
    return true;
}

}  // namespace

std::string describeDevices() {
    std::vector<std::string> paths;
    if (!listEventPaths(paths)) return "ERRO: sem acesso a /dev/input (o Shizuku precisa estar ativo e autorizado)";
    std::ostringstream out;
    int shown = 0;
    for (const auto& path : paths) {
        int fd = open(path.c_str(), O_RDONLY | O_NONBLOCK | O_CLOEXEC);
        if (fd < 0) continue;
        DeviceInfo d;
        d.path = path;
        const bool ok = probe(fd, d);
        close(fd);
        if (!ok || !(d.kbd || d.mouse || d.pad)) continue;
        std::string roles;
        auto add = [&](const char* r) {
            if (!roles.empty()) roles += ",";
            roles += r;
        };
        if (d.kbd) add("teclado");
        if (d.mouse) add("mouse");
        if (d.pad) add("controle");
        char ids[32];
        std::snprintf(ids, sizeof(ids), "%04X:%04X", d.vendor & 0xffff, d.product & 0xffff);
        out << path << '\t' << ascii(d.name) << '\t' << busLabel(d.bus) << '\t' << ids << '\t' << roles << '\n';
        ++shown;
    }
    if (shown == 0) return "";
    return out.str();
}

// ───────────────────────── EvdevReader ─────────────────────────

bool EvdevReader::start() {
    if (running_.exchange(true)) return true;
    core_.reset();
    thread_ = std::thread([this] { loop(); });
    return true;
}

void EvdevReader::stop() {
    if (!running_.exchange(false)) return;
    if (thread_.joinable()) thread_.join();
    for (auto& d : devs_) closeDev(d);
    devs_.clear();
    ignored_.clear();
    publishCounts();
    core_.reset();  // solta todos os toques ainda ativos
}

std::string EvdevReader::diagnostics() const {
    std::ostringstream s;
    s << "dispositivos lidos=" << devCount_.load() << " capturados=" << grabCount_.load()
      << " falhas de captura=" << grabFail_.load() << " erros de leitura=" << readErrors_.load();
    return s.str();
}

void EvdevReader::publishCounts() {
    int grabbed = 0;
    for (const auto& d : devs_) grabbed += d.grabbed ? 1 : 0;
    devCount_ = static_cast<int>(devs_.size());
    grabCount_ = grabbed;
}

void EvdevReader::setGrab(Dev& d, bool on) {
    if (d.grabbed == on) return;
    if (ioctl(d.fd, EVIOCGRAB, on ? 1 : 0) == 0) {
        d.grabbed = on;
    } else if (on) {
        ++grabFail_;
    }
}

void EvdevReader::applyGrab(bool on) {
    for (auto& d : devs_) setGrab(d, on);
    publishCounts();
}

void EvdevReader::closeDev(Dev& d) {
    if (d.fd < 0) return;
    setGrab(d, false);
    close(d.fd);
    d.fd = -1;
}

void EvdevReader::releaseState(Dev& d, int64_t now) {
    for (int code : d.pressed) core_.onKey(code, false, now);
    d.pressed.clear();
    if (d.info.pad) {
        for (int axis : {ABS_X, ABS_Y, ABS_RX, ABS_RY, ABS_HAT0X, ABS_HAT0Y}) {
            core_.onAbs(axis, (d.amin[axis] + d.amax[axis]) / 2, d.amin[axis], d.amax[axis]);
        }
        core_.onAbs(ABS_Z, d.amin[ABS_Z], d.amin[ABS_Z], d.amax[ABS_Z]);
        core_.onAbs(ABS_RZ, d.amin[ABS_RZ], d.amin[ABS_RZ], d.amax[ABS_RZ]);
    }
}

void EvdevReader::rescan(bool grab) {
    std::vector<std::string> paths;
    if (!listEventPaths(paths)) return;

    // Remove dos "ignorados" os caminhos que sumiram (o número pode ser reaproveitado).
    for (auto it = ignored_.begin(); it != ignored_.end();) {
        it = std::find(paths.begin(), paths.end(), *it) == paths.end() ? ignored_.erase(it) : std::next(it);
    }

    for (const auto& path : paths) {
        if (ignored_.count(path)) continue;
        bool open = false;
        for (const auto& d : devs_) open = open || d.info.path == path;
        if (open) continue;

        int fd = ::open(path.c_str(), O_RDONLY | O_NONBLOCK | O_CLOEXEC);
        if (fd < 0) {
            ignored_.insert(path);
            continue;
        }
        Dev d;
        d.fd = fd;
        d.info.path = path;
        if (!probe(fd, d.info) || !(d.info.kbd || d.info.mouse || d.info.pad) || d.info.bus == BUS_VIRTUAL) {
            ::close(fd);
            ignored_.insert(path);
            continue;
        }
        for (int i = 0; i < 0x40; ++i) {
            d.amin[i] = -32768;
            d.amax[i] = 32767;
        }
        if (d.info.pad) {
            for (int i = 0; i < 0x40; ++i) {
                input_absinfo ai{};
                if (ioctl(fd, EVIOCGABS(i), &ai) == 0 && ai.maximum > ai.minimum) {
                    d.amin[i] = ai.minimum;
                    d.amax[i] = ai.maximum;
                }
            }
        }
        if (grab) setGrab(d, true);
        devs_.push_back(std::move(d));
    }
    publishCounts();
}

void EvdevReader::handle(Dev& d, const input_event& e, int64_t now) {
    switch (e.type) {
        case EV_KEY:
            if (e.value == 1) {
                d.pressed.insert(e.code);
                core_.onKey(e.code, true, now);
            } else if (e.value == 0) {
                d.pressed.erase(e.code);
                core_.onKey(e.code, false, now);
            }
            break;
        case EV_REL:
            core_.onRel(e.code, e.value);
            break;
        case EV_ABS:
            if (d.info.pad && e.code < 0x40) core_.onAbs(e.code, e.value, d.amin[e.code], d.amax[e.code]);
            break;
        case EV_SYN:
            // Teclados e controles também enviam SYN_REPORT. Não deixe esses
            // pacotes consumirem ou alterarem o intervalo dos deltas do mouse.
            if (e.code == SYN_REPORT && d.info.mouse) core_.onSyn(now);
            else if (e.code == SYN_DROPPED) releaseState(d, now);
            break;
        default:
            break;
    }
}

void EvdevReader::readDev(Dev& d) {
    input_event evs[64];
    for (;;) {
        ssize_t n = ::read(d.fd, evs, sizeof(evs));
        if (n < 0) {
            if (errno == EINTR) continue;
            if (errno != EAGAIN) {
                ++readErrors_;
                d.dead = true;  // ENODEV: o dispositivo foi desconectado
            }
            return;
        }
        if (n == 0) {
            d.dead = true;
            return;
        }
        const int64_t now = nowMs();
        const size_t cnt = static_cast<size_t>(n) / sizeof(input_event);
        for (size_t i = 0; i < cnt; ++i) handle(d, evs[i], now);
        if (static_cast<size_t>(n) < sizeof(evs)) return;
    }
}

void EvdevReader::loop() {
    setpriority(PRIO_PROCESS, 0, -10);  // melhor esforço; ignora falha
    bool lastPaused = false;
    int64_t lastScan = 0;
    rescan(true);
    lastScan = nowMs();

    while (running_.load()) {
        std::vector<pollfd> fds;
        fds.reserve(devs_.size());
        for (const auto& d : devs_) fds.push_back({d.fd, POLLIN, 0});

        // Acorda no instante exato do próximo quadro do mouse (µs), em vez de
        // múltiplos de 4 ms, que deixavam os quadros com intervalo 8/12 ms.
        int64_t waitUs = 100000;
        if (core_.needsFastTick()) waitUs = std::min<int64_t>(core_.usUntilNextFrame(), 4000);
        int r = 0;
        if (fds.empty()) {
            usleep(static_cast<useconds_t>(std::max<int64_t>(waitUs, 1000)));
        } else {
            timespec ts{};
            ts.tv_sec = static_cast<time_t>(waitUs / 1000000);
            ts.tv_nsec = static_cast<long>((waitUs % 1000000) * 1000);
            r = ppoll(fds.data(), fds.size(), &ts, nullptr);
            if (r < 0 && errno != EINTR) usleep(10000);
        }

        if (r > 0) {
            for (size_t i = 0; i < fds.size() && i < devs_.size(); ++i) {
                if (fds[i].revents & POLLIN) readDev(devs_[i]);
                else if (fds[i].revents & (POLLERR | POLLHUP | POLLNVAL)) devs_[i].dead = true;
            }
        }

        const int64_t now = nowMs();
        bool removed = false;
        for (auto it = devs_.begin(); it != devs_.end();) {
            if (it->dead) {
                releaseState(*it, now);  // evita tecla "presa" quando o dispositivo some
                closeDev(*it);
                it = devs_.erase(it);
                removed = true;
            } else {
                ++it;
            }
        }
        if (removed) publishCounts();

        core_.tick(now);

        const bool paused = core_.state().paused;
        if (paused != lastPaused) {
            applyGrab(!paused);  // pausado: devolve teclado/mouse ao Android
            lastPaused = paused;
        }
        if (now - lastScan >= 1000) {
            rescan(!paused);
            lastScan = now;
        }
    }
}

}  // namespace b13
