/** Seçilen fotoğrafı backend'in kabul ettiği JPEG'e çevirir (docs/03, Fotoğraflar). */

const MAX_BYTES = 1000 * 1000
const MAX_SIDE = 1280
const QUALITIES = [0.85, 0.7, 0.55]

/** Dosya resim olarak açılamazsa hata fırlatır. */
export async function toJpeg(file: Blob): Promise<Blob> {
  const picture = await createImageBitmap(file)
  let scale = Math.min(1, MAX_SIDE / Math.max(picture.width, picture.height))
  // 1 MB'ı aşarsa önce kalitesi, yetmezse ölçüsü düşürülür
  for (;;) {
    const canvas = draw(picture, scale)
    for (const quality of QUALITIES) {
      const jpeg = await encode(canvas, quality)
      if (jpeg.size <= MAX_BYTES) return jpeg
    }
    scale *= 0.75
  }
}

function draw(picture: ImageBitmap, scale: number): HTMLCanvasElement {
  const canvas = document.createElement('canvas')
  canvas.width = Math.max(1, Math.round(picture.width * scale))
  canvas.height = Math.max(1, Math.round(picture.height * scale))
  const pen = canvas.getContext('2d')!
  // JPEG'de saydamlık yoktur; saydam yerler beyaz olur
  pen.fillStyle = 'white'
  pen.fillRect(0, 0, canvas.width, canvas.height)
  pen.imageSmoothingQuality = 'high'
  pen.drawImage(picture, 0, 0, canvas.width, canvas.height)
  return canvas
}

function encode(canvas: HTMLCanvasElement, quality: number): Promise<Blob> {
  return new Promise((resolve, reject) =>
    canvas.toBlob((jpeg) => (jpeg ? resolve(jpeg) : reject(new Error('JPEG yapılamadı'))), 'image/jpeg', quality),
  )
}
