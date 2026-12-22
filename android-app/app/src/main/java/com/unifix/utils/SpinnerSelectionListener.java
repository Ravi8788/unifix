package com.unifix.utils;

import android.view.View;
import android.widget.AdapterView;

public final class SpinnerSelectionListener
        implements AdapterView.OnItemSelectedListener {
    private final Runnable selectionChanged;

    public SpinnerSelectionListener(Runnable selectionChanged) {
        this.selectionChanged = selectionChanged;
    }

    @Override
    public void onItemSelected(
            AdapterView<?> parent,
            View view,
            int position,
            long id
    ) {
        selectionChanged.run();
    }

    @Override
    public void onNothingSelected(AdapterView<?> parent) {
        selectionChanged.run();
    }
}
