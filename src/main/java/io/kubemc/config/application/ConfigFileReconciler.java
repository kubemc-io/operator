package io.kubemc.config.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.config.domain.ConfigFile;

@ControllerConfiguration
public class ConfigFileReconciler implements Reconciler<ConfigFile> {

    @Override
    public UpdateControl<ConfigFile> reconcile(ConfigFile resource, Context<ConfigFile> context) {
        return UpdateControl.noUpdate();
    }
}
