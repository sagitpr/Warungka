package com.warungka.app.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.warungka.app.databinding.ItemOrderHistoryBinding;
import com.warungka.app.model.CartItem;
import com.warungka.app.model.Order;
import com.warungka.app.utils.CurrencyFormatter;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class OrderHistoryAdapter extends RecyclerView.Adapter<OrderHistoryAdapter.OrderViewHolder> {

    private final List<Order> orders = new ArrayList<>();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy, HH:mm", new Locale("in", "ID"));

    public void setOrders(List<Order> orderList) {
        this.orders.clear();
        if (orderList != null) {
            this.orders.addAll(orderList);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemOrderHistoryBinding binding = ItemOrderHistoryBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new OrderViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
        holder.bind(orders.get(position));
    }

    @Override
    public int getItemCount() {
        return orders.size();
    }

    class OrderViewHolder extends RecyclerView.ViewHolder {
        private final ItemOrderHistoryBinding binding;

        public OrderViewHolder(@NonNull ItemOrderHistoryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        public void bind(Order order) {
            binding.tvOrderNumber.setText(order.getOrderNumber());
            binding.tvOrderStatus.setText(order.getStatus());
            binding.tvOrderDate.setText(dateFormat.format(new Date(order.getTimestamp())));
            binding.tvOrderTotal.setText(CurrencyFormatter.formatRupiah(order.getGrandTotal()));

            StringBuilder summary = new StringBuilder();
            if (order.getItems() != null) {
                for (int i = 0; i < order.getItems().size(); i++) {
                    CartItem item = order.getItems().get(i);
                    if (summary.length() > 0) summary.append(", ");
                    summary.append(item.getProduct() != null ? item.getProduct().getName() : "Item")
                            .append(" (x").append(item.getQuantity()).append(")");
                }
            }
            binding.tvOrderDetails.setText(summary.toString());
        }
    }
}
