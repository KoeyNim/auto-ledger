export const TxType = {
  INCOME: 'INCOME',
  EXPENSE: 'EXPENSE',
  TRANSFER: 'TRANSFER',
} as const

export type TxType = (typeof TxType)[keyof typeof TxType]

export const TX_TYPE_LABEL: Record<TxType, string> = {
  [TxType.INCOME]: '수입',
  [TxType.EXPENSE]: '지출',
  [TxType.TRANSFER]: '이체',
}

export const SourceType = {
  EMAIL: 'EMAIL',
  EXCEL: 'EXCEL',
  MANUAL: 'MANUAL',
} as const

export type SourceType = (typeof SourceType)[keyof typeof SourceType]

export const CategoryColor = {
  RED: '#EF4444',
  AMBER: '#F59E0B',
  BLUE: '#3B82F6',
  PURPLE: '#8B5CF6',
  GRAY: '#6B7280',
  EMERALD: '#10B981',
  PINK: '#EC4899',
  TEAL: '#14B8A6',
} as const

export type CategoryColor = (typeof CategoryColor)[keyof typeof CategoryColor]

export const DefaultCategoryName = {
  FOOD: '식비',
  CAFE: '카페/간식',
  TRANSPORT: '교통/차량',
  SHOPPING: '쇼핑/생활',
  FIXED: '고정지출',
  SALARY: '급여/수입',
} as const

export interface Category {
  categoryId: number
  name: string
  txType: TxType
  colorCode: string
  sortOrder?: number
}

export interface Transaction {
  txId: number
  txDate: string // 'YYYY.MM.DD HH:mm'
  txType: TxType
  amount: number
  storeName: string
  paymentMethod: string
  category: Category | null
  memo?: string
  sourceType: SourceType
}
