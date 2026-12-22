package main

/*
#include <jni.h>
*/
import "C"
import "sync"

// Native calls come from the service's lifecycle and health check.
var mu sync.Mutex
var active *tunnel

//export Java_io_github_emydpi_TunnelService_startEngine
func Java_io_github_emydpi_TunnelService_startEngine(env *C.JNIEnv, cls C.jclass, fd, mask, strategy C.jint) C.jboolean {
	mu.Lock()
	defer mu.Unlock()
	if active != nil || mask < 1 || mask > (discord|roblox|customApps) || strategy < 0 || int(strategy) > len(methods) {
		return 0
	}
	method := "auto"
	if strategy != 0 {
		method = methods[strategy-1]
	}
	t, err := start(int(fd), int(mask), method)
	if err != nil {
		return 0
	}
	active = t
	return 1
}

//export Java_io_github_emydpi_TunnelService_alive
func Java_io_github_emydpi_TunnelService_alive(env *C.JNIEnv, cls C.jclass) C.jboolean {
	mu.Lock()
	defer mu.Unlock()
	if active != nil && active.ctx.Err() == nil {
		return 1
	}
	return 0
}

//export Java_io_github_emydpi_TunnelService_stopEngine
func Java_io_github_emydpi_TunnelService_stopEngine(env *C.JNIEnv, cls C.jclass) {
	mu.Lock()
	defer mu.Unlock()
	if active != nil {
		active.close()
		active = nil
	}
}
