import React, { useEffect, useMemo, useState } from 'react'
import {
  Category,
  CategoryColor,
  DefaultCategoryName,
  SourceType,
  TX_TYPE_LABEL,
  Transaction,
  TxType,
} from './types/ledger'

const DEFAULT_CATEGORIES: Category[] = [
  { categoryId: 1, name: DefaultCategoryName.FOOD, txType: TxType.EXPENSE, colorCode: CategoryColor.RED },
  { categoryId: 2, name: DefaultCategoryName.CAFE, txType: TxType.EXPENSE, colorCode: CategoryColor.AMBER },
  { categoryId: 3, name: DefaultCategoryName.TRANSPORT, txType: TxType.EXPENSE, colorCode: CategoryColor.BLUE },
  { categoryId: 4, name: DefaultCategoryName.SHOPPING, txType: TxType.EXPENSE, colorCode: CategoryColor.PURPLE },
  { categoryId: 5, name: DefaultCategoryName.FIXED, txType: TxType.EXPENSE, colorCode: CategoryColor.GRAY },
  { categoryId: 6, name: DefaultCategoryName.SALARY, txType: TxType.INCOME, colorCode: CategoryColor.EMERALD },
]

const SAMPLE_TRANSACTIONS: Transaction[] = [
  {
    txId: 100,
    txDate: '2026.11.01 09:00',
    txType: TxType.INCOME,
    amount: 4500000,
    storeName: '월급여 입금',
    paymentMethod: '토스뱅크',
    category: DEFAULT_CATEGORIES[5],
    sourceType: SourceType.EXCEL,
  },
  {
    txId: 101,
    txDate: '2026.11.14 12:30',
    txType: TxType.EXPENSE,
    amount: 9500,
    storeName: '김밥천국 강남점',
    paymentMethod: '신한카드',
    category: null, // 미분류 상태
    sourceType: SourceType.EMAIL,
  },
  {
    txId: 102,
    txDate: '2026.11.14 08:50',
    txType: TxType.EXPENSE,
    amount: 4500,
    storeName: '스타벅스 코리아',
    paymentMethod: '토스뱅크',
    category: DEFAULT_CATEGORIES[1],
    sourceType: SourceType.EMAIL,
  },
  {
    txId: 103,
    txDate: '2026.11.12 08:40',
    txType: TxType.EXPENSE,
    amount: 14200,
    storeName: '코레일유통',
    paymentMethod: '국민카드',
    category: DEFAULT_CATEGORIES[2],
    sourceType: SourceType.EXCEL,
  },
]

function getTodayLocalDateString(): string {
  const now = new Date()
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  const d = String(now.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

export default function App() {
  const [year, setYear] = useState<number>(() => new Date().getFullYear())
  const [month, setMonth] = useState<number>(() => new Date().getMonth() + 1)
  const [filterMode, setFilterMode] = useState<'ALL' | 'UNCLASSIFIED' | 'EXPENSE' | 'INCOME'>('ALL')
  const [searchKeyword, setSearchKeyword] = useState<string>('')
  const [currentPage, setCurrentPage] = useState<number>(1)
  const [pageSize, setPageSize] = useState<number>(10)
  const [autoRuleChecked, setAutoRuleChecked] = useState<Record<number, boolean>>({})
  const [ruleKeywords, setRuleKeywords] = useState<Record<number, string>>({})
  const [categories, setCategories] = useState<Category[]>(DEFAULT_CATEGORIES)
  const [transactions, setTransactions] = useState<Transaction[]>(SAMPLE_TRANSACTIONS)
  const [backendConnected, setBackendConnected] = useState<boolean>(false)
  const [syncing, setSyncing] = useState<boolean>(false)

  // 수동 입력 폼 State
  const [manualForm, setManualForm] = useState(() => ({
    txDate: getTodayLocalDateString(),
    txType: TxType.EXPENSE as TxType,
    storeName: '',
    amount: '',
    paymentMethod: '현금',
    categoryId: 1,
  }))

  const loadDataFromBackend = async (targetYear: number, targetMonth: number) => {
    try {
      const [catRes, txRes] = await Promise.all([
        fetch('/api/ledger/categories'),
        fetch(`/api/ledger/transactions?year=${targetYear}&month=${targetMonth}`),
      ])
      if (catRes.ok && txRes.ok) {
        const catData: Category[] = await catRes.json()
        const txData: Transaction[] = await txRes.json()
        if (catData.length > 0) setCategories(catData)
        setTransactions(txData)
        setBackendConnected(true)
      }
    } catch {
      setBackendConnected(false)
    }
  }

  useEffect(() => {
    loadDataFromBackend(year, month)
  }, [year, month])

  const handlePrevMonth = () => {
    if (month === 1) {
      setYear((y) => y - 1)
      setMonth(12)
    } else {
      setMonth((m) => m - 1)
    }
  }

  const handleNextMonth = () => {
    if (month === 12) {
      setYear((y) => y + 1)
      setMonth(1)
    } else {
      setMonth((m) => m + 1)
    }
  }

  // 1. 이메일 수동 동기화 호출
  const handleSyncMail = async () => {
    setSyncing(true)
    try {
      const res = await fetch('/api/ledger/sync-mail', { method: 'POST' })
      if (!res.ok) throw new Error(`HTTP ${res.status}`)
      const data = await res.json()
      alert(`이메일 동기화 완료: 신규 ${data.processedCount}건 반영`)
      await loadDataFromBackend(year, month)
    } catch {
      alert('백엔드 서버(8080 포트) 연결을 확인해 주세요.')
    } finally {
      setSyncing(false)
    }
  }

  // 2. 엑셀/ZIP 파일 업로드 호출
  const handleFileUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    if (!e.target.files?.[0]) return
    const formData = new FormData()
    formData.append('file', e.target.files[0])
    try {
      const res = await fetch('/api/ledger/upload', { method: 'POST', body: formData })
      if (!res.ok) throw new Error(`HTTP ${res.status}`)
      const data = await res.json()
      alert(`파일 업로드 완료: 신규 ${data.processedCount}건 반영`)
      await loadDataFromBackend(year, month)
    } catch {
      alert('파일 업로드 실패: 백엔드 서버가 실행 중인지 확인해 주세요.')
    } finally {
      e.target.value = ''
    }
  }

  // 3. 미분류 항목 원클릭 카테고리 배정 (+ 자동분류 룰 등록)
  const handleQuickClassify = async (tx: Transaction, selectedCategory: Category) => {
    const isRule = autoRuleChecked[tx.txId] ?? true
    const keyword = (ruleKeywords[tx.txId] ?? tx.storeName.split(' ')[0]).trim()

    if (backendConnected) {
      try {
        await fetch(`/api/ledger/transactions/${tx.txId}/category`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            categoryId: selectedCategory.categoryId,
            registerAsRule: isRule,
            ruleKeyword: keyword,
          }),
        })
        await loadDataFromBackend(year, month)
        return
      } catch {
        // 오프라인 시 로컬 상태 반영으로 폴백
      }
    }

    setTransactions((prev) =>
      prev.map((item) => {
        if (item.txId === tx.txId || (isRule && !item.category && keyword && item.storeName.includes(keyword))) {
          return { ...item, category: selectedCategory }
        }
        return item
      })
    )
  }

  // 4. 수동 단건 내역 추가
  const handleManualSubmit = async () => {
    const parsedAmount = Number(manualForm.amount)
    if (!manualForm.storeName.trim() || !parsedAmount || parsedAmount <= 0) {
      alert('가맹점명(내용)과 금액을 입력해 주세요.')
      return
    }

    if (backendConnected) {
      try {
        const res = await fetch('/api/ledger/transactions', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            txDate: manualForm.txDate,
            txType: manualForm.txType,
            storeName: manualForm.storeName,
            amount: parsedAmount,
            paymentMethod: manualForm.paymentMethod,
            categoryId: manualForm.categoryId,
          }),
        })
        if (res.ok) {
          setManualForm({ ...manualForm, storeName: '', amount: '' })
          await loadDataFromBackend(year, month)
          return
        }
      } catch {
        // 오프라인 시 로컬 상태 반영
      }
    }

    const selectedCat = categories.find((c) => c.categoryId === manualForm.categoryId) || null
    const newTx: Transaction = {
      txId: Date.now(),
      txDate: `${manualForm.txDate.replace(/-/g, '.')} 12:00`,
      txType: manualForm.txType,
      amount: parsedAmount,
      storeName: manualForm.storeName.trim(),
      paymentMethod: manualForm.paymentMethod || '현금',
      category: selectedCat,
      sourceType: SourceType.MANUAL,
    }
    setTransactions((prev) => [newTx, ...prev])
    setManualForm({ ...manualForm, storeName: '', amount: '' })
  }

  const totalIncome = useMemo(
    () => transactions.filter((t) => t.txType === TxType.INCOME).reduce((sum, t) => sum + t.amount, 0),
    [transactions]
  )
  const totalExpense = useMemo(
    () => transactions.filter((t) => t.txType === TxType.EXPENSE).reduce((sum, t) => sum + t.amount, 0),
    [transactions]
  )
  const netSavings = totalIncome - totalExpense
  const unclassifiedCount = transactions.filter((t) => !t.category).length

  const filteredTransactions = useMemo(() => {
    return transactions.filter((t) => {
      if (filterMode === 'UNCLASSIFIED' && t.category !== null) return false
      if (filterMode === 'EXPENSE' && t.txType !== TxType.EXPENSE) return false
      if (filterMode === 'INCOME' && t.txType !== TxType.INCOME) return false
      if (searchKeyword.trim() && !t.storeName.toLowerCase().includes(searchKeyword.trim().toLowerCase())) {
        return false
      }
      return true
    })
  }, [transactions, filterMode, searchKeyword])

  const totalPages = Math.max(1, Math.ceil(filteredTransactions.length / pageSize))

  useEffect(() => {
    setCurrentPage(1)
  }, [year, month, filterMode, searchKeyword, pageSize])

  useEffect(() => {
    if (currentPage > totalPages) {
      setCurrentPage(totalPages)
    }
  }, [currentPage, totalPages])

  const paginatedTransactions = useMemo(() => {
    const startIndex = (currentPage - 1) * pageSize
    return filteredTransactions.slice(startIndex, startIndex + pageSize)
  }, [filteredTransactions, currentPage, pageSize])

  const pageNumbers = useMemo(() => {
    const maxVisible = 5
    const half = Math.floor(maxVisible / 2)
    let start = Math.max(1, currentPage - half)
    const end = Math.min(totalPages, start + maxVisible - 1)
    start = Math.max(1, end - maxVisible + 1)
    const pages: number[] = []
    for (let i = start; i <= end; i++) {
      pages.push(i)
    }
    return pages
  }, [currentPage, totalPages])

  const categoryBreakdown = useMemo(() => {
    const map = new Map<string, { name: string; colorCode: string; sum: number }>()
    for (const tx of transactions) {
      if (tx.txType !== TxType.EXPENSE) continue
      const key = tx.category ? tx.category.name : '미분류'
      const color = tx.category ? tx.category.colorCode : CategoryColor.AMBER
      const cur = map.get(key) || { name: key, colorCode: color, sum: 0 }
      cur.sum += tx.amount
      map.set(key, cur)
    }
    return Array.from(map.values()).sort((a, b) => b.sum - a.sum)
  }, [transactions])

  return (
    <div className="min-h-screen bg-slate-50 p-6 font-sans text-slate-900">
      {/* 상단 헤더 & 액션 바 */}
      <header className="mb-6 flex flex-wrap items-center justify-between gap-4 rounded-xl bg-white p-5 shadow-sm">
        <div className="flex items-center gap-4">
          <h1 className="text-xl font-bold tracking-tight">나만의 가계부 워크스페이스</h1>
          <div className="flex items-center gap-2 rounded-lg bg-slate-100 px-3 py-1.5 text-sm font-semibold">
            <button onClick={handlePrevMonth} className="px-1.5 hover:text-blue-600">
              &lt;
            </button>
            <span>
              {year}년 {month}월
            </span>
            <button onClick={handleNextMonth} className="px-1.5 hover:text-blue-600">
              &gt;
            </button>
          </div>
          <span
            className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
              backendConnected ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'
            }`}
          >
            {backendConnected ? '● DB 연동됨' : '○ 로컬 미리보기 모드'}
          </span>
        </div>

        <div className="flex items-center gap-3">
          <button
            onClick={handleSyncMail}
            disabled={syncing}
            className="rounded-lg bg-slate-800 px-4 py-2 text-sm font-medium text-white hover:bg-slate-700 disabled:opacity-50"
          >
            {syncing ? '동기화 중...' : '📩 메일함 동기화'}
          </button>
          <label className="cursor-pointer rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-500">
            📂 엑셀 / ZIP 업로드
            <input type="file" accept=".xlsx,.xls,.zip" onChange={handleFileUpload} className="hidden" />
          </label>
        </div>
      </header>

      {/* 요약 카드 4종 */}
      <section className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-xl bg-white p-5 shadow-sm">
          <p className="text-xs font-medium text-slate-500">이번 달 수입</p>
          <p className="mt-1 text-2xl font-bold text-emerald-600">+{totalIncome.toLocaleString()}원</p>
        </div>
        <div className="rounded-xl bg-white p-5 shadow-sm">
          <p className="text-xs font-medium text-slate-500">이번 달 지출</p>
          <p className="mt-1 text-2xl font-bold text-rose-600">-{totalExpense.toLocaleString()}원</p>
        </div>
        <div className="rounded-xl bg-white p-5 shadow-sm">
          <p className="text-xs font-medium text-slate-500">순저축액</p>
          <p className="mt-1 text-2xl font-bold text-slate-900">
            {netSavings >= 0 ? '+' : ''}
            {netSavings.toLocaleString()}원
          </p>
        </div>
        <div
          onClick={() => setFilterMode(filterMode === 'UNCLASSIFIED' ? 'ALL' : 'UNCLASSIFIED')}
          className="cursor-pointer rounded-xl border-2 border-amber-200 bg-amber-50 p-5 shadow-sm transition hover:bg-amber-100"
        >
          <p className="text-xs font-semibold text-amber-800">⚠️ 미분류 내역 (클릭하여 필터)</p>
          <p className="mt-1 text-2xl font-bold text-amber-600">{unclassifiedCount}건</p>
        </div>
      </section>

      {/* 메인 좌우 분할 영역 */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        {/* 좌측(8칸): 거래 내역 및 빠른 분류 */}
        <section className="rounded-xl bg-white p-6 shadow-sm lg:col-span-8">
          <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
            <div className="flex flex-wrap gap-2">
              <button
                onClick={() => setFilterMode('ALL')}
                className={`rounded-lg px-3 py-1.5 text-sm font-medium ${
                  filterMode === 'ALL' ? 'bg-slate-900 text-white' : 'bg-slate-100 text-slate-600'
                }`}
              >
                전체 내역 ({transactions.length})
              </button>
              <button
                onClick={() => setFilterMode('UNCLASSIFIED')}
                className={`rounded-lg px-3 py-1.5 text-sm font-medium ${
                  filterMode === 'UNCLASSIFIED' ? 'bg-amber-500 text-white' : 'bg-amber-50 text-amber-700'
                }`}
              >
                ⚠️ 미분류만 보기 ({unclassifiedCount})
              </button>
              <button
                onClick={() => setFilterMode('EXPENSE')}
                className={`rounded-lg px-3 py-1.5 text-sm font-medium ${
                  filterMode === 'EXPENSE' ? 'bg-rose-600 text-white' : 'bg-slate-100 text-slate-600'
                }`}
              >
                지출
              </button>
              <button
                onClick={() => setFilterMode('INCOME')}
                className={`rounded-lg px-3 py-1.5 text-sm font-medium ${
                  filterMode === 'INCOME' ? 'bg-emerald-600 text-white' : 'bg-slate-100 text-slate-600'
                }`}
              >
                수입
              </button>
            </div>

            <div className="flex items-center gap-2">
              <input
                type="text"
                placeholder="가맹점명 검색..."
                value={searchKeyword}
                onChange={(e) => setSearchKeyword(e.target.value)}
                className="rounded-lg border border-slate-200 px-3 py-1.5 text-sm focus:border-blue-500 focus:outline-none"
              />
              <select
                value={pageSize}
                onChange={(e) => setPageSize(Number(e.target.value))}
                aria-label="페이지당 표시 건수"
                className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-sm text-slate-600 focus:border-blue-500 focus:outline-none"
              >
                <option value={10}>10건씩</option>
                <option value={20}>20건씩</option>
                <option value={50}>50건씩</option>
              </select>
            </div>
          </div>

          <div className="divide-y divide-slate-100">
            {filteredTransactions.length === 0 && (
              <p className="py-10 text-center text-sm text-slate-400">표시할 거래 내역이 없습니다.</p>
            )}
            {paginatedTransactions.map((tx) => (
              <div key={tx.txId} className="py-3.5">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-4">
                    <span className="w-28 text-xs text-slate-400">{tx.txDate}</span>
                    <div>
                      <p className="font-semibold text-slate-800">{tx.storeName}</p>
                      <p className="text-xs text-slate-400">
                        {tx.paymentMethod} · {tx.sourceType}
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center gap-4">
                    <span
                      className={`font-bold ${
                        tx.txType === TxType.INCOME ? 'text-emerald-600' : 'text-slate-900'
                      }`}
                    >
                      {tx.txType === TxType.EXPENSE ? '-' : '+'}
                      {tx.amount.toLocaleString()}원
                    </span>

                    {tx.category ? (
                      <span
                        className="rounded-full px-3 py-1 text-xs font-semibold text-white"
                        style={{ backgroundColor: tx.category.colorCode }}
                      >
                        {tx.category.name}
                      </span>
                    ) : (
                      <span className="rounded-full bg-amber-100 px-3 py-1 text-xs font-bold text-amber-700">
                        미분류
                      </span>
                    )}
                  </div>
                </div>

                {/* 미분류 상태일 때만 하단에 '원클릭 빠른 분류 바' 노출 */}
                {!tx.category && (
                  <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-50 p-3 text-xs">
                    <div className="flex items-center gap-2">
                      <input
                        type="checkbox"
                        checked={autoRuleChecked[tx.txId] ?? true}
                        onChange={(e) =>
                          setAutoRuleChecked({ ...autoRuleChecked, [tx.txId]: e.target.checked })
                        }
                        className="rounded border-slate-300"
                      />
                      <span className="text-slate-600">자동 분류 키워드 등록:</span>
                      <input
                        type="text"
                        value={ruleKeywords[tx.txId] ?? tx.storeName.split(' ')[0]}
                        onChange={(e) =>
                          setRuleKeywords({ ...ruleKeywords, [tx.txId]: e.target.value })
                        }
                        className="w-28 rounded border border-slate-300 bg-white px-2 py-1 font-medium text-slate-800"
                      />
                    </div>

                    <div className="flex flex-wrap items-center gap-1.5">
                      <span className="mr-1 text-slate-400">항목 선택 즉시 반영:</span>
                      {categories.map((cat) => (
                        <button
                          key={cat.categoryId}
                          onClick={() => handleQuickClassify(tx, cat)}
                          className="rounded-md border border-slate-200 bg-white px-2.5 py-1 font-medium text-slate-700 shadow-sm hover:border-blue-500 hover:text-blue-600"
                        >
                          {cat.name}
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            ))}
          </div>

          {/* 페이지네이션 바 */}
          {filteredTransactions.length > 0 && (
            <div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-4 text-sm">
              <span className="text-xs text-slate-500">
                총 {filteredTransactions.length}건 중 {(currentPage - 1) * pageSize + 1}–
                {Math.min(currentPage * pageSize, filteredTransactions.length)}건 표시 ({currentPage} / {totalPages}{' '}
                페이지)
              </span>

              <div className="flex items-center gap-1">
                <button
                  onClick={() => setCurrentPage(1)}
                  disabled={currentPage === 1}
                  className="rounded-md border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-600 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  «
                </button>
                <button
                  onClick={() => setCurrentPage((p) => Math.max(1, p - 1))}
                  disabled={currentPage === 1}
                  className="rounded-md border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-600 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  이전
                </button>

                {pageNumbers.map((page) => (
                  <button
                    key={page}
                    onClick={() => setCurrentPage(page)}
                    className={`min-w-[30px] rounded-md px-2.5 py-1 text-xs font-semibold transition ${
                      page === currentPage
                        ? 'bg-slate-900 text-white'
                        : 'border border-slate-200 text-slate-600 hover:bg-slate-100'
                    }`}
                  >
                    {page}
                  </button>
                ))}

                <button
                  onClick={() => setCurrentPage((p) => Math.min(totalPages, p + 1))}
                  disabled={currentPage === totalPages}
                  className="rounded-md border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-600 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  다음
                </button>
                <button
                  onClick={() => setCurrentPage(totalPages)}
                  disabled={currentPage === totalPages}
                  className="rounded-md border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-600 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  »
                </button>
              </div>
            </div>
          )}
        </section>

        {/* 우측(4칸): 수동 단건 입력 폼 & 항목별 지출 비중 */}
        <aside className="space-y-6 lg:col-span-4">
          <div className="rounded-xl bg-white p-6 shadow-sm">
            <h2 className="mb-4 text-base font-bold text-slate-800">✍️ 수동 내역 추가 (현금/이체)</h2>
            <div className="space-y-3 text-sm">
              <div className="grid grid-cols-2 gap-2">
                <input
                  type="date"
                  value={manualForm.txDate}
                  onChange={(e) => setManualForm({ ...manualForm, txDate: e.target.value })}
                  className="rounded-lg border border-slate-200 px-3 py-2"
                />
                <select
                  value={manualForm.txType}
                  onChange={(e) =>
                    setManualForm({
                      ...manualForm,
                      txType: e.target.value as TxType,
                    })
                  }
                  className="rounded-lg border border-slate-200 px-3 py-2"
                >
                  <option value={TxType.EXPENSE}>{TX_TYPE_LABEL[TxType.EXPENSE]}</option>
                  <option value={TxType.INCOME}>{TX_TYPE_LABEL[TxType.INCOME]}</option>
                  <option value={TxType.TRANSFER}>{TX_TYPE_LABEL[TxType.TRANSFER]}</option>
                </select>
              </div>
              <input
                type="text"
                placeholder="내용 / 가맹점명 (예: 축의금, 당근마켓)"
                value={manualForm.storeName}
                onChange={(e) => setManualForm({ ...manualForm, storeName: e.target.value })}
                className="w-full rounded-lg border border-slate-200 px-3 py-2"
              />
              <div className="grid grid-cols-2 gap-2">
                <input
                  type="number"
                  placeholder="금액 (원)"
                  value={manualForm.amount}
                  onChange={(e) => setManualForm({ ...manualForm, amount: e.target.value })}
                  className="rounded-lg border border-slate-200 px-3 py-2"
                />
                <select
                  value={manualForm.categoryId}
                  onChange={(e) => setManualForm({ ...manualForm, categoryId: Number(e.target.value) })}
                  className="rounded-lg border border-slate-200 px-3 py-2"
                >
                  {categories.map((c) => (
                    <option key={c.categoryId} value={c.categoryId}>
                      {c.name}
                    </option>
                  ))}
                </select>
              </div>
              <input
                type="text"
                placeholder="결제수단 (기본: 현금)"
                value={manualForm.paymentMethod}
                onChange={(e) => setManualForm({ ...manualForm, paymentMethod: e.target.value })}
                className="w-full rounded-lg border border-slate-200 px-3 py-2"
              />
              <button
                onClick={handleManualSubmit}
                className="w-full rounded-lg bg-slate-900 py-2.5 font-semibold text-white hover:bg-slate-800"
              >
                + 내역 직접 등록
              </button>
            </div>
          </div>

          <div className="rounded-xl bg-white p-6 shadow-sm">
            <h2 className="mb-4 text-base font-bold text-slate-800">📊 항목별 지출 비중</h2>
            <div className="space-y-3 text-sm">
              {categoryBreakdown.length === 0 && (
                <p className="text-xs text-slate-400">지출 내역이 없습니다.</p>
              )}
              {categoryBreakdown.map((item) => {
                const pct = totalExpense > 0 ? Math.round((item.sum / totalExpense) * 100) : 0
                return (
                  <div key={item.name}>
                    <div className="mb-1 flex justify-between text-xs font-medium">
                      <span className="text-slate-700">{item.name}</span>
                      <span className="text-slate-500">
                        {pct}% ({item.sum.toLocaleString()}원)
                      </span>
                    </div>
                    <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
                      <div
                        className="h-full rounded-full"
                        style={{
                          width: `${Math.max(pct, 4)}%`,
                          backgroundColor: item.colorCode,
                        }}
                      />
                    </div>
                  </div>
                )
              })}
            </div>
          </div>
        </aside>
      </div>
    </div>
  )
}
