package com.example.smt;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.text.NumberFormat;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class DashboardActivity extends AppCompatActivity {

    // Toggle-able regions
    private NestedScrollView dashboardContent;
    private View lockedOverlay;
    private ProgressBar pbLoading;
    private MaterialButton btnScanToStart;
    private FloatingActionButton fabScan;

    // Manual entry fallback (broken scanner / unreadable barcode)
    private TextInputLayout tilManualRuncard;
    private TextInputEditText etManualRuncard;

    // Quick-action cards
    private MaterialCardView cardSplit, cardMerge, cardCombine, cardHold;

    // Runcard panel views
    private TextView tvRuncardNo, tvWorkOrderNo, tvWorkCenter, tvProduct;
    private EditText etReceiveQty;
    private MaterialButton btnReject, btnSubmit;

    // Keep a handle so we can cancel an in-flight request if needed.
    private Call<RuncardScanResult> activeCall;

    // Guards against re-triggering a scan/fetch while one is already running.
    // We use this instead of disabling the FAB, because disabling a Material
    // FloatingActionButton drops its elevation to 0 (its internal state
    // animator's disabled state), making it sink behind the bottom bar.
    private boolean isFetching = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        bindViews();
        showLockedState();
        setupBottomNav();

        // Scan triggers — FAB and the overlay button both kick off a scan.
        // Replace the simulated value with the real scanner result string.
        View.OnClickListener scanListener = v ->
                onScanSuccess("RC-2024-001");

        fabScan.setOnClickListener(scanListener);
        btnScanToStart.setOnClickListener(scanListener);

        setupManualEntry();
        setupActionListeners();
    }

    /**
     * Wires the loaded-dashboard actions: the four Quick Action cards plus the
     * Reject / Submit buttons in the Runcard panel. These only do anything once
     * the dashboard is unlocked (setActionsEnabled(true)).
     */
    private void setupActionListeners() {
        // Quick Action grid — placeholder Toasts for now.
        cardSplit.setOnClickListener(v ->
                Toast.makeText(this, "Split Action Clicked", Toast.LENGTH_SHORT).show());
        cardMerge.setOnClickListener(v ->
                Toast.makeText(this, "Merge Action Clicked", Toast.LENGTH_SHORT).show());
        cardCombine.setOnClickListener(v ->
                Toast.makeText(this, "Combine Action Clicked", Toast.LENGTH_SHORT).show());
        cardHold.setOnClickListener(v ->
                Toast.makeText(this, "Hold Action Clicked", Toast.LENGTH_SHORT).show());

        // Runcard panel actions.
        btnReject.setOnClickListener(v ->
                Toast.makeText(this, "Reject Action Triggered", Toast.LENGTH_SHORT).show());
        btnSubmit.setOnClickListener(v -> submitReceiveQty());
    }

    /**
     * Reads the Receive Qty and either flags an empty field or confirms the value.
     */
    private void submitReceiveQty() {
        String qty = etReceiveQty.getText() == null ? "" : etReceiveQty.getText().toString().trim();
        if (TextUtils.isEmpty(qty)) {
            etReceiveQty.setError("Please enter a quantity");
            etReceiveQty.requestFocus();
            return;
        }
        etReceiveQty.setError(null);
        Toast.makeText(this, "Submitted Qty: " + qty, Toast.LENGTH_SHORT).show();
    }

    /**
     * Manual entry fallback: lets the operator type a Runcard / Work Order id
     * when the camera or scanner is unavailable. Both the end-icon tap and the
     * keyboard "search" action funnel into the SAME data-fetch path as the scanner.
     */
    private void setupManualEntry() {
        // End-icon (search) tap.
        tilManualRuncard.setEndIconOnClickListener(v -> submitManualEntry());

        // Keyboard action (IME "search"/"done") on the input field.
        etManualRuncard.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE) {
                submitManualEntry();
                return true;
            }
            return false;
        });
    }

    /**
     * Validate the typed id and hand it to the exact same entry point the
     * scanner uses ({@link #onScanSuccess(String)}).
     */
    private void submitManualEntry() {
        String manualId = etManualRuncard.getText() == null
                ? "" : etManualRuncard.getText().toString().trim();

        if (TextUtils.isEmpty(manualId)) {
            tilManualRuncard.setError("Please enter a Runcard or Work Order");
            return;
        }

        tilManualRuncard.setError(null);
        onScanSuccess(manualId);
    }

    /**
     * Bottom navigation actions. The center FAB (scan) is wired in onCreate.
     */
    private void setupBottomNav() {
        // Home → refresh / reset the dashboard to the initial locked state.
        findViewById(R.id.navHome).setOnClickListener(v -> showLockedState());

        // Explore → placeholder for the full data screen.
        findViewById(R.id.navExplore).setOnClickListener(v ->
                Toast.makeText(this, "Navigate to All Runcard Data", Toast.LENGTH_SHORT).show());

        // Plan → placeholder for the production overview screen.
        findViewById(R.id.navPlan).setOnClickListener(v ->
                Toast.makeText(this, "Navigate to Production Overview", Toast.LENGTH_SHORT).show());

        // AI → placeholder for the AI chatbot.
        findViewById(R.id.navAi).setOnClickListener(v ->
                Toast.makeText(this, "Open AI Chatbot", Toast.LENGTH_SHORT).show());
    }

    private void bindViews() {
        dashboardContent = findViewById(R.id.dashboardContent);
        lockedOverlay = findViewById(R.id.lockedOverlay);
        pbLoading = findViewById(R.id.pbLoading);
        btnScanToStart = findViewById(R.id.btnScanToStart);
        fabScan = findViewById(R.id.fabScan);
        tilManualRuncard = findViewById(R.id.tilManualRuncard);
        etManualRuncard = findViewById(R.id.etManualRuncard);

        cardSplit = findViewById(R.id.cardSplit);
        cardMerge = findViewById(R.id.cardMerge);
        cardCombine = findViewById(R.id.cardCombine);
        cardHold = findViewById(R.id.cardHold);

        tvRuncardNo = findViewById(R.id.tvRuncardNo);
        tvWorkOrderNo = findViewById(R.id.tvWorkOrderNo);
        tvWorkCenter = findViewById(R.id.tvWorkCenter);
        tvProduct = findViewById(R.id.tvProduct);
        etReceiveQty = findViewById(R.id.etReceiveQty);
        btnReject = findViewById(R.id.btnReject);
        btnSubmit = findViewById(R.id.btnSubmit);
    }

    // ============================================================
    // 1) SCAN TRIGGER
    // ============================================================

    /**
     * Entry point after a barcode (Runcard / Work Order) is scanned.
     * Captures the scanned string and starts the data fetch.
     */
    public void onScanSuccess(String scannedId) {
        if (TextUtils.isEmpty(scannedId)) {
            Toast.makeText(this, "Empty scan. Please try again.", Toast.LENGTH_SHORT).show();
            return;
        }
        fetchRuncard(scannedId.trim());
    }

    // ============================================================
    // 2 + 3) LOADING STATE + API FETCH
    // ============================================================

    private void fetchRuncard(String scannedId) {
        // Ignore taps while a request is already in flight.
        if (isFetching) {
            return;
        }
        isFetching = true;
        showLoading(true);

        // ===== TEMPORARY: UI testing with mockup data =====
        // The real backend currently returns 404 (empty DB), so the live API
        // call is bypassed. Re-enable the block below when the backend is ready.
        loadMockupData();

        /* ----- REAL API CALL (disabled for UI testing) -----
        activeCall = RetrofitProvider.productionApi().getRuncardByScan(scannedId);
        activeCall.enqueue(new Callback<RuncardScanResult>() {
            @Override
            public void onResponse(@NonNull Call<RuncardScanResult> call,
                                   @NonNull Response<RuncardScanResult> response) {
                isFetching = false;
                showLoading(false);

                if (response.isSuccessful() && response.body() != null) {
                    // 4 + 5) populate + unlock
                    populateAndUnlock(response.body());
                } else if (response.code() == 404) {
                    showError("Runcard not found. Please try again.");
                } else {
                    showError("Server error (" + response.code() + "). Please try again.");
                }
            }

            @Override
            public void onFailure(@NonNull Call<RuncardScanResult> call, @NonNull Throwable t) {
                isFetching = false;
                if (call.isCanceled()) {
                    return;
                }
                showLoading(false);
                showError("Network error. Check your connection and try again.");
            }
        });
        ----- END REAL API CALL ----- */
    }

    /**
     * TEMPORARY (UI testing only): fakes a successful scan without hitting the
     * backend. Simulates a 1.5s network delay, then populates the UI and unlocks
     * the dashboard exactly like a real successful API response would.
     *
     * Delete this method (and re-enable the real call in {@link #fetchRuncard})
     * once the backend database is populated.
     */
    private void loadMockupData() {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            // Guard against the Activity being torn down during the fake delay.
            if (isFinishing() || isDestroyed()) {
                return;
            }

            RuncardScanResult mock = new RuncardScanResult();
            mock.runcardId = "RC-MOCK-999";
            mock.workOrder = "WO-MOCK-001";
            mock.workCenter = "WC-Assembly-Test";
            mock.productName = "Mockup Smart Device V1";
            mock.goodQty = 500;

            isFetching = false;
            showLoading(false);      // hide spinner, restore button/FAB
            populateAndUnlock(mock); // fill fields + make dashboard VISIBLE
        }, 1500L);
    }

    /**
     * Toggle the loading indicator inside the overlay. The overlay stays
     * visible the whole time so the dashboard remains locked until success.
     */
    private void showLoading(boolean loading) {
        pbLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnScanToStart.setVisibility(loading ? View.GONE : View.VISIBLE);

        // Block re-triggering a scan while one request is already running.
        // NOTE: do NOT call fabScan.setEnabled(false) — a Material FAB's internal
        // state animator drops elevation/translationZ to 0 in the disabled state,
        // which makes it sink behind the bottom bar. setClickable() blocks taps
        // without touching the drawable state, so the FAB stays put. Re-taps are
        // also guarded by isFetching.
        btnScanToStart.setEnabled(!loading);
        fabScan.setClickable(!loading);
    }

    // ============================================================
    // 4 + 5) POPULATE UI + UNLOCK
    // ============================================================

    private void populateAndUnlock(RuncardScanResult data) {
        tvRuncardNo.setText(safe(data.runcardId));
        tvWorkOrderNo.setText(safe(data.workOrder));
        tvWorkCenter.setText(safe(data.workCenter));
        tvProduct.setText(safe(data.productName));
        etReceiveQty.setText(NumberFormat.getInstance(Locale.US).format(data.goodQty));

        unlockDashboard();
    }

    /** Reveal the dashboard and enable every action. */
    private void unlockDashboard() {
        lockedOverlay.setVisibility(View.GONE);
        dashboardContent.setVisibility(View.VISIBLE);
        setActionsEnabled(true);
    }

    // ============================================================
    // 6) ERROR HANDLING
    // ============================================================

    private void showError(String message) {
        // Overlay stays up so the operator can scan again.
        new AlertDialog.Builder(this)
                .setTitle("Scan Failed")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    // ============================================================
    // LOCKED STATE (initial) + helpers
    // ============================================================

    private void showLockedState() {
        isFetching = false;
        lockedOverlay.setVisibility(View.VISIBLE);
        dashboardContent.setVisibility(View.INVISIBLE);
        pbLoading.setVisibility(View.GONE);
        fabScan.setClickable(true);
        setActionsEnabled(false);

        etManualRuncard.setText("");
        tilManualRuncard.setError(null);

        tvRuncardNo.setText("—");
        tvWorkOrderNo.setText("—");
        tvWorkCenter.setText("—");
        tvProduct.setText("—");
        etReceiveQty.setText("");
    }

    private void setActionsEnabled(boolean enabled) {
        float alpha = enabled ? 1f : 0.5f;

        for (View v : new View[]{cardSplit, cardMerge, cardCombine, cardHold,
                btnReject, btnSubmit, etReceiveQty}) {
            v.setEnabled(enabled);
            v.setAlpha(alpha);
        }
        etReceiveQty.setFocusable(enabled);
        etReceiveQty.setFocusableInTouchMode(enabled);
    }

    private static String safe(String value) {
        return TextUtils.isEmpty(value) ? "—" : value;
    }

    @Override
    protected void onDestroy() {
        if (activeCall != null) {
            activeCall.cancel();
        }
        super.onDestroy();
    }
}
