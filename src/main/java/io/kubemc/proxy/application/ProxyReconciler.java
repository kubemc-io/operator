package io.kubemc.proxy.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.proxy.api.v1alpha1.Proxy;

@ControllerConfiguration
public class ProxyReconciler implements Reconciler<Proxy> {

    @Override
    public UpdateControl<Proxy> reconcile(Proxy resource, Context<Proxy> context) {
        return UpdateControl.noUpdate();
    }
}
