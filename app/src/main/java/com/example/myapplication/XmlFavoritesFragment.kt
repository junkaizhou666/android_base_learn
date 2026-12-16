package com.example.myapplication

import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.myapplication.databinding.FragmentXmlFavoritesBinding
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
        val adapter = FavoriteListAdapter { article -> onArticleClick?.invoke(article) }
        with(views.articles) {
            layoutManager = LinearLayoutManager(context)
            addItemDecoration(DividerItemDecoration(context, DividerItemDecoration.VERTICAL))
            this.adapter = adapter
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
        // Room 每次发出新的列表快照。空列表传 null 可立即清空，避免旧数据闪现。
        adapter.submitList(articles.ifEmpty { null })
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
