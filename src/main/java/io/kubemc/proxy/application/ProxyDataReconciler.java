package io.kubemc.proxy.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.proxy.api.v1alpha1.ProxyData;

@ControllerConfiguration
public class ProxyDataReconciler implements Reconciler<ProxyData> {

    @Override
    public UpdateControl<ProxyData> reconcile(ProxyData resource, Context<ProxyData> context) {
        return UpdateControl.noUpdate();
    }
}
