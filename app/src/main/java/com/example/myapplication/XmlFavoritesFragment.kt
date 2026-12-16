package com.example.myapplication

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.myapplication.databinding.FragmentXmlFavoritesBinding
import com.example.myapplication.databinding.ItemFavoriteArticleBinding
import kotlinx.coroutines.launch

class XmlFavoritesFragment : Fragment(R.layout.fragment_xml_favorites) {
    // 导航由外层 NavDisplay 处理，Fragment 不再维护第二套返回栈。
    internal var onArticleClick: ((Article) -> Unit)? = null
    internal var onBack: (() -> Unit)? = null

    private var binding: FragmentXmlFavoritesBinding? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val views = FragmentXmlFavoritesBinding.bind(view)
        binding = views
        Log.d("ArticleLifecycle", "XmlFavoritesFragment.onViewCreated view=${view.hashCode()}")

        // 和 Compose 收藏页、详情页使用同一个 Activity 作用域的 ViewModel。
        val viewModel = (requireActivity() as MainActivity).favoritesViewModel
        val adapter = FavoriteListAdapter()
        views.articles.adapter = adapter
        views.articles.setOnItemClickListener { _, _, position, _ ->
            onArticleClick?.invoke(adapter.getItem(position))
        }
        views.back.setOnClickListener { onBack?.invoke() }

        // 视图停止时取消收集，重新显示时再从 Room 获取最新收藏。
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.favorites.collect { state ->
                    render(state, adapter, viewModel::retryRead)
                }
            }
        }
    }

    private fun render(state: FavoriteListState, adapter: FavoriteListAdapter, retry: () -> Unit) {
        val views = binding ?: return
        val articles = (state as? FavoriteListState.Content)?.articles.orEmpty()
        val failed = state == FavoriteListState.ReadFailed
        views.loading.isVisible = state == FavoriteListState.Loading
        views.articles.isVisible = articles.isNotEmpty()
        views.messagePanel.isVisible = failed || (state is FavoriteListState.Content && articles.isEmpty())
        if (views.messagePanel.isVisible) {
            views.message.setText(if (failed) R.string.favorites_read_failed else R.string.favorites_empty)
            views.action.setText(if (failed) R.string.retry_action else R.string.favorites_browse)
            views.action.setOnClickListener { if (failed) retry() else onBack?.invoke() }
        }
        adapter.submit(articles)
    }

    override fun onDestroyView() {
        // Fragment 可能比它的 View 活得更久，不能让旧 Binding 持有整棵视图树。
        binding?.articles?.adapter = null
        binding = null
        Log.d("ArticleLifecycle", "XmlFavoritesFragment.onDestroyView binding cleared")
        super.onDestroyView()
    }

    override fun onDetach() {
        onArticleClick = null
        onBack = null
        super.onDetach()
    }
}

internal class FavoriteListAdapter : BaseAdapter() {
    private var articles: List<Article> = emptyList()

    fun submit(items: List<Article>) {
        articles = items
        notifyDataSetChanged()
    }

    override fun getCount() = articles.size
    override fun getItem(position: Int) = articles[position]
    override fun getItemId(position: Int) = getItem(position).id.toLong()
    override fun hasStableIds() = true

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView?.tag as? ItemFavoriteArticleBinding
            ?: ItemFavoriteArticleBinding.inflate(LayoutInflater.from(parent.context), parent, false)
                .also { it.root.tag = it }
        val article = getItem(position)
        row.title.text = article.title
        row.author.text = article.author ?: parent.context.getString(R.string.article_unknown_author)
        return row.root
    }
}
