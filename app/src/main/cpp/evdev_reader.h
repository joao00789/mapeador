#pragma once

#include <atomic>
#include <set>
#include <string>
#include <thread>
#include <vector>

#include "mapper_core.h"

struct input_event;

namespace b13 {

struct DeviceInfo {
    std::string path;
    std::string name;
    int bus = 0;
    int vendor = 0;
    int product = 0;
    bool kbd = false;
    bool mouse = false;
    bool pad = false;
};

// Texto, uma linha por dispositivo:  caminho \t nome \t conexão \t VID:PID \t funções
std::string describeDevices();

// Lê /dev/input/event* (precisa de permissão shell/root), captura os dispositivos
// (EVIOCGRAB) e entrega os eventos ao MapperCore.
class EvdevReader {
public:
    explicit EvdevReader(MapperCore& core) : core_(core) {}
    ~EvdevReader() { stop(); }

    bool start();
    void stop();
    bool running() const { return running_.load(); }
    std::string diagnostics() const;

private:
    struct Dev {
        int fd = -1;
        DeviceInfo info;
        bool grabbed = false;
        bool dead = false;
        std::set<int> pressed;
        int amin[0x40];
        int amax[0x40];
    };

    void loop();
    void rescan(bool grab);
    void readDev(Dev& d);
    void handle(Dev& d, const input_event& e, int64_t now);
    void releaseState(Dev& d, int64_t now);
    void closeDev(Dev& d);
    void setGrab(Dev& d, bool on);
    void applyGrab(bool on);
    void publishCounts();

    MapperCore& core_;
    std::thread thread_;
    std::atomic<bool> running_{false};
    std::vector<Dev> devs_;
    std::set<std::string> ignored_;
    std::atomic<int> devCount_{0};
    std::atomic<int> grabCount_{0};
    std::atomic<int> grabFail_{0};
    std::atomic<int> readErrors_{0};
};

}  // namespace b13
