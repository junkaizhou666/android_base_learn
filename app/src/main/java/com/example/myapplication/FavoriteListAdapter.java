package com.example.myapplication;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.databinding.ItemFavoriteArticleBinding;

final class FavoriteListAdapter extends ListAdapter<Article, FavoriteListAdapter.ArticleViewHolder> {
    interface OnArticleClickListener {
        void onArticleClick(@NonNull Article article);
    }

    static final DiffUtil.ItemCallback<Article> DIFF = new DiffUtil.ItemCallback<Article>() {
        @Override
        public boolean areItemsTheSame(@NonNull Article oldItem, @NonNull Article newItem) {
            // 标题可能相同，Room 主键才是文章的身份。
            return oldItem.getId() == newItem.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull Article oldItem, @NonNull Article newItem) {
            // Kotlin data class 的 equals 会比较标题、作者、链接等字段。
            return oldItem.equals(newItem);
        }
    };

    private final OnArticleClickListener listener;

    FavoriteListAdapter(@NonNull OnArticleClickListener listener) {
        super(DIFF);
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return getItem(position).getId();
    }

    @NonNull
    @Override
    public ArticleViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemFavoriteArticleBinding binding = ItemFavoriteArticleBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        ArticleViewHolder holder = new ArticleViewHolder(binding);
        holder.itemView.setOnClickListener(view -> {
            // 增删可能改变行号。点击时再取位置，忽略已移除的行。
            int position = holder.getAdapterPosition();
            if (position != RecyclerView.NO_POSITION) {
                listener.onArticleClick(getItem(position));
            }
        });
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull ArticleViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    static final class ArticleViewHolder extends RecyclerView.ViewHolder {
        private final ItemFavoriteArticleBinding binding;

        ArticleViewHolder(@NonNull ItemFavoriteArticleBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull Article article) {
            binding.title.setText(article.getTitle());
            // 复用时也要覆盖空字段，否则可能残留上一行的作者。
            String author = article.getAuthor();
            binding.author.setText(author != null ? author
                    : itemView.getContext().getString(R.string.article_unknown_author));
        }
    }
}
