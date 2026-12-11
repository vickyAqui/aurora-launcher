/**
 * Stardust Engine - Terra dos Sonhos / Yellow Star Galaxy
 * Renders subtle twinkling stars and rare shooting stars over a dreamy
 * galaxy gradient background.
 *
 * Performance notes:
 * - Each star is pre-rendered once to a small offscreen canvas (sprite),
 *   so the per-frame loop only calls drawImage (no per-frame shadowBlur).
 * - The two full-screen nebula gradients are cached and recreated only on resize.
 */

interface Star {
  x: number
  y: number
  size: number
  baseAlpha: number
  alpha: number
  twinkleSpeed: number
  twinklePhase: number
  color: string
  type: 'dot' | 'sparkle4' | 'sparkle8'
  floatSpeedY: number
  floatSpeedX: number
  sprite: HTMLCanvasElement
}

interface ShootingStar {
  x: number
  y: number
  length: number
  speed: number
  angle: number
  alpha: number
  active: boolean
}

export function initStardustCanvas(canvasId: string = 'stardust-canvas') {
  const canvas = document.getElementById(canvasId) as HTMLCanvasElement
  if (!canvas) return

  const ctx = canvas.getContext('2d')
  if (!ctx) return

  let width = 0
  let height = 0
  let stars: Star[] = []
  let shootingStars: ShootingStar[] = []
  let animationFrameId: number
  let grad1: CanvasGradient | null = null
  let grad2: CanvasGradient | null = null

  // Quem pediu menos movimento ao sistema vê o céu parado, sem loop nem estrelas cadentes.
  const reducedMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false

  // Palette celestial vibrante: branco, lavanda, violeta e azul-gelo (aurora)
  const STAR_COLORS = ['#ffffff', '#f5f2ff', '#d9ccff', '#b49cf0', '#7fd0f5', '#66d2ea', '#c3b4ff', '#a9e6f7']

  function createStarSprite(star: Star): HTMLCanvasElement {
    const radius = star.size
    const glow = radius * 2.2
    const size = Math.max(6, Math.ceil(radius * 2 + glow * 2))
    const sprite = document.createElement('canvas')
    sprite.width = size
    sprite.height = size
    const sc = sprite.getContext('2d')
    if (!sc) return sprite

    const center = size / 2
    sc.clearRect(0, 0, size, size)
    sc.shadowColor = star.color
    sc.shadowBlur = glow
    sc.fillStyle = star.color

    if (star.type === 'dot') {
      sc.beginPath()
      sc.arc(center, center, radius, 0, Math.PI * 2)
      sc.fill()
      return sprite
    }

    const points = star.type === 'sparkle4' ? 4 : 8
    const innerFactor = star.type === 'sparkle4' ? 0.38 : 0.5
    const maxR = radius * 1.7

    sc.beginPath()
    for (let i = 0; i < points; i++) {
      const angle = (i * Math.PI * 2) / points
      const r = i % 2 === 0 ? maxR : maxR * innerFactor
      const x = center + Math.cos(angle) * r
      const y = center + Math.sin(angle) * r
      if (i === 0) sc.moveTo(x, y)
      else sc.lineTo(x, y)
    }
    sc.closePath()
    sc.fill()
    return sprite
  }

  function resize() {
    width = window.innerWidth
    height = window.innerHeight
    const dpr = Math.min(window.devicePixelRatio || 1, 2)
    canvas.width = width * dpr
    canvas.height = height * dpr
    canvas.style.width = `${width}px`
    canvas.style.height = `${height}px`
    ctx!.setTransform(dpr, 0, 0, dpr, 0, 0)
    createStars()

    grad1 = ctx!.createRadialGradient(width * 0.2, height * 0.18, 50, width * 0.2, height * 0.18, width * 0.5)
    grad1.addColorStop(0, 'rgba(127, 119, 221, 0.12)')
    grad1.addColorStop(1, 'rgba(0, 0, 0, 0)')

    grad2 = ctx!.createRadialGradient(width * 0.8, height * 0.8, 50, width * 0.8, height * 0.8, width * 0.6)
    grad2.addColorStop(0, 'rgba(102, 210, 234, 0.09)')
    grad2.addColorStop(1, 'rgba(0, 0, 0, 0)')
  }

  function createStars() {
    stars = []
    // Densidade média: estrelado presente, sem poluir
    const count = Math.max(34, Math.floor((width * height) / 18000))

    for (let i = 0; i < count; i++) {
      const typeRand = Math.random()
      let type: Star['type'] = 'dot'
      if (typeRand > 0.88) type = 'sparkle8'
      else if (typeRand > 0.68) type = 'sparkle4'

      const size =
        type === 'dot'
          ? Math.random() * 1 + 0.5
          : type === 'sparkle4'
            ? Math.random() * 0.8 + 1.1
            : Math.random() * 0.8 + 1.3

      const star: Star = {
        x: Math.random() * width,
        y: Math.random() * height,
        size,
        baseAlpha: Math.random() * 0.18 + 0.1,
        alpha: Math.random(),
        twinkleSpeed: Math.random() * 0.02 + 0.008,
        twinklePhase: Math.random() * Math.PI * 2,
        color: STAR_COLORS[Math.floor(Math.random() * STAR_COLORS.length)],
        type,
        floatSpeedY: -(Math.random() * 0.06 + 0.02),
        floatSpeedX: (Math.random() - 0.5) * 0.05,
        sprite: undefined as unknown as HTMLCanvasElement
      }
      star.sprite = createStarSprite(star)
      stars.push(star)
    }
  }

  function spawnShootingStar() {
    if (reducedMotion) return
    if (shootingStars.length < 2 && Math.random() < 0.006) {
      shootingStars.push({
        x: Math.random() * (width * 0.8),
        y: Math.random() * (height * 0.4),
        length: Math.random() * 60 + 40,
        speed: Math.random() * 7 + 5,
        angle: Math.PI / 4 + (Math.random() - 0.5) * 0.2, // ~45 deg
        alpha: 1,
        active: true
      })
    }
  }

  function render() {
    ctx!.clearRect(0, 0, width, height)

    // Render static nebula radial highlights (subtle, cached gradients)
    if (grad1) {
      ctx!.fillStyle = grad1
      ctx!.fillRect(0, 0, width, height)
    }
    if (grad2) {
      ctx!.fillStyle = grad2
      ctx!.fillRect(0, 0, width, height)
    }

    // Update & draw stars (sprites = no per-frame shadowBlur)
    for (const star of stars) {
      star.twinklePhase += star.twinkleSpeed
      star.alpha = star.baseAlpha + Math.sin(star.twinklePhase) * 0.2
      star.alpha = Math.max(0.05, Math.min(0.95, star.alpha))

      // Float upward gently
      star.y += star.floatSpeedY
      star.x += star.floatSpeedX

      if (star.y < -10) star.y = height + 10
      if (star.x < -10) star.x = width + 10
      if (star.x > width + 10) star.x = -10

      const sprite = star.sprite
      ctx!.globalAlpha = star.alpha
      ctx!.drawImage(sprite, star.x - sprite.width / 2, star.y - sprite.height / 2)
    }
    ctx!.globalAlpha = 1

    // Spawn & render shooting stars
    spawnShootingStar()

    for (let idx = shootingStars.length - 1; idx >= 0; idx--) {
      const s = shootingStars[idx]
      if (!s.active) {
        shootingStars.splice(idx, 1)
        continue
      }

      s.x += Math.cos(s.angle) * s.speed
      s.y += Math.sin(s.angle) * s.speed
      s.alpha -= 0.015

      if (s.alpha <= 0 || s.x > width || s.y > height) {
        s.active = false
        continue
      }

      const headX = s.x
      const headY = s.y
      const tailX = s.x - Math.cos(s.angle) * s.length
      const tailY = s.y - Math.sin(s.angle) * s.length

      const grad = ctx!.createLinearGradient(tailX, tailY, headX, headY)
      grad.addColorStop(0, 'rgba(144, 216, 240, 0)')
      grad.addColorStop(0.7, 'rgba(172, 120, 235, 0.45)')
      grad.addColorStop(1, 'rgba(255, 255, 255, 0.8)')

      ctx!.save()
      ctx!.globalAlpha = s.alpha
      ctx!.strokeStyle = grad
      ctx!.lineWidth = 1.5
      ctx!.lineCap = 'round'
      ctx!.shadowColor = '#66d2ea'
      ctx!.shadowBlur = 6
      ctx!.beginPath()
      ctx!.moveTo(tailX, tailY)
      ctx!.lineTo(headX, headY)
      ctx!.stroke()
      ctx!.restore()
    }

    if (!reducedMotion) animationFrameId = requestAnimationFrame(render)
  }

  window.addEventListener('resize', () => {
    resize()
    if (reducedMotion) render()
  })
  resize()
  render()

  return () => {
    window.removeEventListener('resize', resize)
    cancelAnimationFrame(animationFrameId)
  }
}
