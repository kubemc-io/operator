package io.kubemc.proxy.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.proxy.api.v1alpha1.ProxyConfig;

@ControllerConfiguration
public class ProxyConfigReconciler implements Reconciler<ProxyConfig> {

    @Override
    public UpdateControl<ProxyConfig> reconcile(ProxyConfig resource, Context<ProxyConfig> context) {
        return UpdateControl.noUpdate();
    }
}
