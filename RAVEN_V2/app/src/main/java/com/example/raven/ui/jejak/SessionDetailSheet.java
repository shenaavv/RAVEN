package com.example.raven.ui.jejak;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.raven.R;
import com.example.raven.data.SessionRepository;
import com.example.raven.data.db.ActivityRecord;
import com.example.raven.tracking.TrackingState;
import com.example.raven.util.Fmt;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.List;

/**
 * Detail ringkas satu sesi: metrik + sketsa rute. Data dikirim lewat argumen dari riwayat
 * (record sudah ada di Room), sehingga tidak perlu query ulang.
 */
public class SessionDetailSheet extends BottomSheetDialogFragment {

    private static final String ARG_TYPE = "type";
    private static final String ARG_START = "start";
    private static final String ARG_DISTANCE = "distance";
    private static final String ARG_DURATION = "duration";
    private static final String ARG_STEPS = "steps";
    private static final String ARG_CALORIES = "calories";
    private static final String ARG_ROUTE = "route";

    public static SessionDetailSheet newInstance(ActivityRecord r) {
        Bundle b = new Bundle();
        b.putString(ARG_TYPE, r.type);
        b.putLong(ARG_START, r.startTime);
        b.putDouble(ARG_DISTANCE, r.distanceM);
        b.putLong(ARG_DURATION, r.durationSec);
        b.putInt(ARG_STEPS, r.steps);
        b.putInt(ARG_CALORIES, r.calories);
        b.putString(ARG_ROUTE, r.route);
        SessionDetailSheet sheet = new SessionDetailSheet();
        sheet.setArguments(b);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        return inflater.inflate(R.layout.sheet_session_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle state) {
        super.onViewCreated(v, state);
        Bundle a = requireArguments();

        String type = a.getString(ARG_TYPE, "RUN");
        long start = a.getLong(ARG_START);
        double distanceM = a.getDouble(ARG_DISTANCE);
        long durationSec = a.getLong(ARG_DURATION);
        int steps = a.getInt(ARG_STEPS);
        int calories = a.getInt(ARG_CALORIES);

        ((TextView) v.findViewById(R.id.tvDetailType)).setText(TrackingState.labelFor(requireContext(), type));
        ((TextView) v.findViewById(R.id.tvDetailDate)).setText(Fmt.timeAgo(start));
        ((TextView) v.findViewById(R.id.tvDetailDistance)).setText(Fmt.distance(distanceM));
        ((TextView) v.findViewById(R.id.tvDetailTime)).setText(Fmt.duration(durationSec));
        double pace = distanceM > 0 ? durationSec / (distanceM / 1000.0) : 0;
        ((TextView) v.findViewById(R.id.tvDetailPace)).setText(Fmt.pace(pace));
        ((TextView) v.findViewById(R.id.tvDetailSteps)).setText(String.valueOf(steps));
        ((TextView) v.findViewById(R.id.tvDetailCalories)).setText(calories + " kkal");

        List<double[]> route = SessionRepository.decodeRoute(a.getString(ARG_ROUTE));
        RouteSketchView sketch = v.findViewById(R.id.routeSketch);
        TextView noRoute = v.findViewById(R.id.tvDetailNoRoute);
        boolean hasRoute = route.size() >= 2;
        sketch.setVisibility(hasRoute ? View.VISIBLE : View.GONE);
        noRoute.setVisibility(hasRoute ? View.GONE : View.VISIBLE);
        if (hasRoute) sketch.setRoute(route);

        v.findViewById(R.id.btnDetailClose).setOnClickListener(x -> dismiss());
    }
}
