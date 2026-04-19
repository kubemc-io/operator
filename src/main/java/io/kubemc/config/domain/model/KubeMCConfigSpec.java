package io.kubemc.config.domain.model;

public class KubeMCConfigSpec {

    private RegistryRef registry;
    private ObjectStoreRef objectStore;
    private BlockStoreRef blockStore;

    public RegistryRef getRegistry() {
        return registry;
    }

    public void setRegistry(RegistryRef registry) {
        this.registry = registry;
    }

    public ObjectStoreRef getObjectStore() {
        return objectStore;
    }

    public void setObjectStore(ObjectStoreRef objectStore) {
        this.objectStore = objectStore;
    }

    public BlockStoreRef getBlockStore() {
        return blockStore;
    }

    public void setBlockStore(BlockStoreRef blockStore) {
        this.blockStore = blockStore;
    }
}
