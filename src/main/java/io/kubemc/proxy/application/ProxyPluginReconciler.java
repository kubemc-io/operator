package io.kubemc.proxy.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.proxy.api.v1alpha1.ProxyPlugin;

@ControllerConfiguration
public class ProxyPluginReconciler implements Reconciler<ProxyPlugin> {

    @Override
    public UpdateControl<ProxyPlugin> reconcile(ProxyPlugin resource, Context<ProxyPlugin> context) {
        return UpdateControl.noUpdate();
    }
}