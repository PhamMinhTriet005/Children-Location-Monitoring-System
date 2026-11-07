package com.example.clms

import android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.RecursiveTask

class TodoAdapter(
    private val todos: MutableList<Todo>
) : RecyclerView.Adapter<TodoAdapter.TodoViewHolder>() {
    class TodoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)

    override fun onCreateViewHolder(
        p0: ViewGroup,
        p1: Int
    ): TodoViewHolder {
        return TodoViewHolder(
            LayoutInflater.from(p0.context).inflate(
                R.layout.item_todo,
                p0,
                false
            )
        )
    }
    fun addTodo(todo: Todo) {
        todos.add(todo)
        notifyItemInserted(todos.size - 1)

    }
    fun deleteAll() {
        todos.removeAll { todo ->
            todo.ischecked
        }
        notifyDataSetChanged()
    }
    private fun toggleStrikeThrough(tvTodoTitle: TextView, isChecked: Boolean) {
        if(isChecked) {
            tvTodoTitle.paintFlags = tvTodoTitle.paintFlags or STRIKE_THRU_TEXT_FLAG
        } else {
            tvTodoTitle.paintFlags = tvTodoTitle.paintFlags and STRIKE_THRU_TEXT_FLAG.inv()
        }
    }

    override fun onBindViewHolder(p0: TodoViewHolder, p1: Int) {
        var curTodo = todos[p1]
        p0.itemView.apply {
            val tvTodoTitle = findViewById<TextView>(R.id.tvTodoTitle)
            val cbDone = findViewById<CheckBox>(R.id.cbDone)
            tvTodoTitle.text = curTodo.title
            cbDone.isChecked = curTodo.ischecked
            toggleStrikeThrough(tvTodoTitle,curTodo.ischecked)
            cbDone.setOnCheckedChangeListener { _, bool ->
                toggleStrikeThrough(tvTodoTitle,bool)
                curTodo.ischecked = !curTodo.ischecked
            }



        }
    }

    override fun getItemCount(): Int {
        return todos.size
    }
}


