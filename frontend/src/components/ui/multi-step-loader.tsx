import { AnimatePresence, motion, useReducedMotion } from 'motion/react'
import { Check, Circle, LoaderCircle, X } from 'lucide-react'
import { useEffect, useRef } from 'react'
import { buttonStyles } from './buttonStyles'

type LoadingState = { text: string }

export function MultiStepLoader({ loadingStates, loading, activeStep, onCancel }: {
  loadingStates: LoadingState[]
  loading: boolean
  activeStep: number
  onCancel: () => void
}) {
  const reducedMotion = useReducedMotion()
  const cancelRef = useRef<HTMLButtonElement>(null)
  useEffect(() => {
    if (!loading) return
    const previous = document.activeElement
    cancelRef.current?.focus()
    return () => {
      if (previous instanceof HTMLElement && previous.isConnected) previous.focus()
    }
  }, [loading])

  return (
    <AnimatePresence>
      {loading && (
        <motion.div
          className="analysis-loader fixed inset-0 z-[100] flex items-center justify-center p-4"
          initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
          transition={{ duration: reducedMotion ? 0 : 0.18 }}
          role="dialog" aria-modal="true" aria-labelledby="analysis-loader-title"
          onKeyDown={event => {
            if (event.key === 'Escape') onCancel()
            if (event.key === 'Tab') { event.preventDefault(); cancelRef.current?.focus() }
          }}
        >
          <motion.div className="analysis-loader-panel w-full max-w-md rounded-2xl border p-6 shadow-xl"
            initial={{ y: reducedMotion ? 0 : 10 }} animate={{ y: 0 }}
            transition={{ duration: reducedMotion ? 0 : 0.2 }}>
            <div className="flex items-start justify-between gap-3">
              <div>
                <p className="analysis-loader-accent text-xs font-semibold uppercase tracking-widest">NoticeLens</p>
                <h2 id="analysis-loader-title" className="mt-1 text-xl font-semibold">Analyzing notice</h2>
              </div>
              <button ref={cancelRef} type="button" onClick={onCancel}
                className={buttonStyles('icon')} aria-label="Cancel analysis">
                <X size={18} aria-hidden="true" />
              </button>
            </div>
            <ol className="mt-6 space-y-4" aria-label="Analysis steps">
              {loadingStates.map((step, index) => (
                <motion.li key={step.text} layout={!reducedMotion} aria-current={index === activeStep ? 'step' : undefined}
                  className={index === activeStep ? 'analysis-loader-accent flex items-center gap-3 font-semibold' : 'analysis-loader-muted flex items-center gap-3'}>
                  {index < activeStep ? <Check size={20} aria-hidden="true" /> :
                    index === activeStep ? <LoaderCircle size={20} aria-hidden="true" className={reducedMotion ? '' : 'animate-spin'} /> :
                      <Circle size={20} aria-hidden="true" />}
                  <span>{step.text}</span>
                </motion.li>
              ))}
            </ol>
            <p className="sr-only" role="status" aria-live="polite">{loadingStates[activeStep]?.text}</p>
            <p className="analysis-loader-muted mt-6 text-sm">Large PDFs may take a little longer.</p>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}
