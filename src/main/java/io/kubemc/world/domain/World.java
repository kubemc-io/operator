package io.kubemc.world.domain;

public record World(String name, long seed, String generator, String serverRef) {
}
