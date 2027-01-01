package com.edrift.mt09gp.ui;

import android.content.Context;
import android.widget.VideoView;
import com.edrift.mt09gp.game.IntroModel;

/** VideoView that letterboxes the 9:16 intro montage: measures to
 *  the largest 540x960-aspect rect inside the offered size, so the
 *  picture is never stretched on Fold inner, landscape or portrait. */
public final class IntroVideoView extends VideoView {
    public IntroVideoView(Context context) { super(context); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int availW = MeasureSpec.getSize(widthSpec);
        int availH = MeasureSpec.getSize(heightSpec);
        float[] r = IntroModel.fitRect(availW, availH);
        setMeasuredDimension(Math.round(r[2]), Math.round(r[3]));
    }
}
