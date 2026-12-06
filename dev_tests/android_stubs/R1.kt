package androidx.compose.runtime
import kotlin.reflect.KProperty
interface State<T> { val value: T }
interface MutableState<T> : State<T> { override var value: T }
class SnapshotMutableState<T>(override var value: T) : MutableState<T>
fun <T> mutableStateOf(v: T): MutableState<T> = SnapshotMutableState(v)
operator fun <T> State<T>.getValue(t: Any?, p: KProperty<*>): T = value
operator fun <T> MutableState<T>.setValue(t: Any?, p: KProperty<*>, v: T) { value = v }
class MutableIntState(var intValue: Int)
fun mutableIntStateOf(v: Int) = MutableIntState(v)
operator fun MutableIntState.getValue(t: Any?, p: KProperty<*>): Int = intValue
operator fun MutableIntState.setValue(t: Any?, p: KProperty<*>, v: Int) { intValue = v }
class MutableLongState(var longValue: Long)
fun mutableLongStateOf(v: Long) = MutableLongState(v)
operator fun MutableLongState.getValue(t: Any?, p: KProperty<*>): Long = longValue
operator fun MutableLongState.setValue(t: Any?, p: KProperty<*>, v: Long) { longValue = v }
