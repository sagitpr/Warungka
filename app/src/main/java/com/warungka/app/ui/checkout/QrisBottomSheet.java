package com.warungka.app.ui.checkout;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.warungka.app.databinding.BottomSheetQrisBinding;
import com.warungka.app.utils.CurrencyFormatter;

public class QrisBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_AMOUNT = "arg_amount";

    public interface OnPaymentConfirmedListener {
        void onPaymentConfirmed();
    }

    private BottomSheetQrisBinding binding;
    private double amount = 0.0;
    private OnPaymentConfirmedListener listener;

    public static QrisBottomSheet newInstance(double totalAmount) {
        QrisBottomSheet sheet = new QrisBottomSheet();
        Bundle args = new Bundle();
        args.putDouble(ARG_AMOUNT, totalAmount);
        sheet.setArguments(args);
        return sheet;
    }

    public void setOnPaymentConfirmedListener(OnPaymentConfirmedListener listener) {
        this.listener = listener;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            amount = getArguments().getDouble(ARG_AMOUNT, 0.0);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = BottomSheetQrisBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        binding.tvQrisAmount.setText(CurrencyFormatter.formatRupiah(amount));

        binding.btnSimulateSuccess.setOnClickListener(v -> {
            if (listener != null) {
                listener.onPaymentConfirmed();
            }
            dismiss();
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
