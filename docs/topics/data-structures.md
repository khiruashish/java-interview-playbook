# Data structures and Big-O

Code for these is in [DataStructures.java](../practice/data-structures.md) (25 checks) and [CodingProblems.java](../practice/coding-problems.md) (38 checks).

## Costs to know

| Structure | Java class | Read | Search | Insert | Delete |
|---|---|---|---|---|---|
| Array | `int[]` | O(1) | O(n) | – | – |
| Dynamic array | `ArrayList` | O(1) | O(n) | O(1) at end*, O(n) inside | O(n) |
| Linked list | `LinkedList` | O(n) | O(n) | O(1) at ends | O(1) at ends |
| Stack, queue | `ArrayDeque` | O(1) at ends | O(n) | O(1)* | O(1) |
| Hash table | `HashMap` | – | O(1) average | O(1) average | O(1) average |
| Balanced tree | `TreeMap` | – | O(log n) | O(log n) | O(log n) |
| Heap | `PriorityQueue` | O(1) smallest | O(n) | O(log n) | O(log n) smallest |

\* On average: now and then the array has to grow.

!!! info "Correction"

    Older notes suggest `Stack`, `LinkedList` and `Hashtable`. Use `ArrayDeque` for stacks and queues, and `HashMap` or `ConcurrentHashMap` for tables. A plain binary search tree is O(n) in the worst case, when values arrive sorted; `TreeMap` stays balanced.

| Sort | Average | Worst | Extra space | Stable |
|---|---|---|---|---|
| Insertion | O(n²) | O(n²), O(n) if nearly sorted | O(1) | Yes |
| Merge | O(n log n) | O(n log n) | O(n) | Yes |
| Quick | O(n log n) | O(n²) | O(log n) | No |
| Heap | O(n log n) | O(n log n) | O(1) | No |

Java uses a quicksort variant for primitives and TimSort, a stable merge sort, for objects.

## Big-O rules

1. Drop constants: O(2n) is O(n).
2. Keep the largest term: O(n² + n) is O(n²).
3. Steps after each other add, nested steps multiply. Two different inputs give O(a + b) or O(a × b).
4. Halving the input each time is O(log n).
5. Recursion uses stack space: depth n means O(n) memory.

!!! warning "Trap"

    `list.contains()` inside a loop is O(n²). Use a `HashSet`.

## Which technique fits?

| The question says | Try |
|---|---|
| Pair with a sum, duplicates, counts | Hash map or set |
| Sorted array | Binary search or two pointers |
| Longest or shortest substring | Sliding window |
| Top K, K-th largest | Heap of size K |
| Matching brackets, undo | Stack |
| Fewest steps, by level | Breadth-first search |
| All paths, connected parts | Depth-first search |
| Order with dependencies | Topological sort |
| Number of ways, minimum cost | Dynamic programming |
| Loop in a linked list | Slow and fast pointers |

## Questions

### Array vs linked list?

Arrays read by index in O(1) and are kind to the CPU cache. Linked lists insert in O(1) only if you already hold the node; finding it is O(n). `ArrayList` wins almost always.

### BFS vs DFS?

BFS uses a queue and finds the fewest steps in an unweighted graph. DFS uses a stack or recursion and often needs less memory on wide graphs. Both are O(V + E). Mark visited nodes, or a cycle never ends.

### Which traversal gives sorted output from a BST?

In-order.

### How do you check that a tree is a BST?

Pass an allowed range down. Checking each node only against its own children is the common mistake.

### What if the data does not fit in memory?

Read in parts, sort each part to disk, and merge them. Or partition by hash and handle each part alone. For a stream, keep only what you need, such as a heap of size K.

## In a coding round

1. Repeat the question. Ask about size, duplicates, nulls and ordering.
2. State the simple solution and its cost before improving it.
3. Say the plan, then write code with clear names.
4. Test aloud: empty, one item, duplicates, large input.
5. Finish with time and space cost, and what you would change.
