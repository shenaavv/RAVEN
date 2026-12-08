package com.example.raven.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.raven.R;
import com.example.raven.ui.CoachViewModel;

import java.util.ArrayList;
import java.util.List;

/** Percakapan dengan AI Coach: dua tipe baris (pengguna & coach). */
public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.ChatHolder> {

    private static final int TYPE_USER = 1;
    private static final int TYPE_COACH = 0;

    private List<CoachViewModel.Message> items = new ArrayList<>();

    public void submit(List<CoachViewModel.Message> messages) {
        items = messages == null ? new ArrayList<>() : messages;
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position).fromUser ? TYPE_USER : TYPE_COACH;
    }

    @NonNull
    @Override
    public ChatHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = viewType == TYPE_USER ? R.layout.item_chat_user : R.layout.item_chat_ai;
        View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        return new ChatHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ChatHolder holder, int position) {
        holder.bubble.setText(items.get(position).text);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ChatHolder extends RecyclerView.ViewHolder {

        private final TextView bubble;

        ChatHolder(@NonNull View itemView) {
            super(itemView);
            bubble = itemView.findViewById(R.id.tv_bubble);
        }
    }
}
