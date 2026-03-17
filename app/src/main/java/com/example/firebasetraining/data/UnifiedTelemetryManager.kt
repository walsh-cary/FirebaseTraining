package com.example.firebasetraining.data

import android.os.Bundle
import com.example.firebasetraining.domain.TelemetryManager
import com.google.firebase.Firebase
import com.google.firebase.analytics.analytics
import com.google.firebase.crashlytics.crashlytics
import com.datadog.android.rum.GlobalRumMonitor
import com.datadog.android.rum.RumActionType
import io.opentelemetry.api.GlobalOpenTelemetry

class UnifiedTelemetryManager : TelemetryManager {

    private val tracer = GlobalOpenTelemetry.getTracer("unified-telemetry")
    private val activeSpans = mutableMapOf<String, io.opentelemetry.api.trace.Span>()

    override fun logEvent(name: String, properties: Map<String, Any>) {
        // Firebase
        val bundle = Bundle().apply {
            properties.forEach { (k, v) -> putString(k, v.toString()) }
        }
        Firebase.analytics.logEvent(name, bundle)

        // Datadog
        GlobalRumMonitor.get().addAction(RumActionType.CUSTOM, name, properties)

        // Splunk
        tracer.spanBuilder(name)
            .setAttribute("workflow.name", name) // Makes it appear in the "Events" tab
            .startSpan()
            .end()
    }

    override fun recordError(e: Throwable, message: String) {
        // Crashlytics Non-Fatal
        Firebase.crashlytics.recordException(e)

        // Splunk RUM Error (via OpenTelemetry)
        val tracer = GlobalOpenTelemetry.getTracer("unified-telemetry")
        val span = tracer.spanBuilder("error").startSpan()
        span.recordException(e)
        span.setAttribute("message", message)
        span.end()
    }

    override fun startTrace(traceName: String) {
        // Datadog manual view
        GlobalRumMonitor.get().startView(traceName, traceName)

        // Splunk span
        val span = tracer.spanBuilder(traceName)
            .setAttribute("workflow.name", traceName)
            .startSpan()
        activeSpans[traceName] = span
    }

    override fun stopTrace(traceName: String) {
        // Datadog
        GlobalRumMonitor.get().stopView(traceName)

        // Splunk stop span
        activeSpans[traceName]?.end()
        activeSpans.remove(traceName)
    }
}
