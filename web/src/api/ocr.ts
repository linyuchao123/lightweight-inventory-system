import { createWorker, type Worker } from 'tesseract.js'

export interface RecognizedProduct {
  name: string
  spec: string
  unit: string
  referencePrice: number
  raw: string
}

let workerPromise: Promise<Worker> | null = null

function getWorker(): Promise<Worker> {
  if (!workerPromise) {
    workerPromise = createWorker('chi_sim', 1, {
      langPath: '/tessdata',
      gzip: true,
      logger: () => {},
    }).catch((error: unknown) => {
      workerPromise = null
      throw error
    })
  }
  return workerPromise
}

/** 从识别文本里抓能填进商品表单的字段；抓不到的留空，交给人工补。 */
export function parseRecognizedProduct(text: string): RecognizedProduct {
  const lines = text.split(/\r?\n/).map((line) => line.trim()).filter(Boolean)
  const label = (names: string): string => {
    for (const line of lines) {
      const match = new RegExp(`(?:${names})\\s*[:：]?\\s*([^\\s，,；;]+)`).exec(line)
      if (match) return match[1].replace(/[¥￥]/g, '').trim()
    }
    return ''
  }

  const priceText = label('单价|价格|售价|参考价') || ((text.match(/[¥￥]\s*(\d+(?:\.\d{1,2})?)/) ?? [])[1] ?? '')
  const price = Number.parseFloat(priceText)
  const spec = label('规格|型号')
  const unit = label('单位') || guessUnit(spec || text)
  const name = label('品名|名称|商品名')
    || lines.find((line) => line.length >= 2 && line.length <= 24 && !/^\d+([.,]\d+)?$/.test(line)
      && !/(单价|价格|规格|单位|数量|合计|总计|¥|￥)/.test(line))
    || ''

  return {
    name,
    spec,
    unit,
    referencePrice: Number.isFinite(price) ? price : 0,
    raw: text,
  }
}

function guessUnit(text: string): string {
  const units = ['箱', '瓶', '袋', '盒', '包', '桶', '罐', '支', '个', '千克', '公斤', '克', '毫升', '升']
  return units.find((unit) => text.includes(unit)) ?? ''
}

/** 全程在浏览器本地识别，图片不上传；语言包来自 public/tessdata。 */
export async function recognizeProductImage(file: File): Promise<RecognizedProduct> {
  const worker = await getWorker()
  const result = await worker.recognize(file)
  return parseRecognizedProduct(result.data.text)
}
